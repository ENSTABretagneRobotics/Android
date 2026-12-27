package com.example.gpssvcsrv;

import android.app.Activity;
import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.util.Log;
import android.view.Menu;
import android.widget.SeekBar;

public class MainActivity extends Activity {

	private final static String TAG = "GPSSvcSrv MainActivity";
	private static final int LOCATION_PERMISSION = 1;

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		setContentView(R.layout.activity_main);

		Log.d(TAG, "onCreate()");

		startGpsService();

		SeekBar seekBar1 = (SeekBar) findViewById(R.id.seekBar1);
		seekBar1.setProgress(50);
		seekBar1.setOnSeekBarChangeListener(new SlideToStartStop(this));

		//finish();
	}

	private void startGpsService() {
		if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
			requestPermissions(new String[] { Manifest.permission.ACCESS_FINE_LOCATION,
					Manifest.permission.ACCESS_COARSE_LOCATION }, LOCATION_PERMISSION);
			return;
		}
		Intent i = new Intent(this, GPSSvcSrv.class);
		i.setAction("START");
		startService(i);
	}

	@Override
	public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
		super.onRequestPermissionsResult(requestCode, permissions, grantResults);
		if (requestCode == LOCATION_PERMISSION &&
				checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
			startGpsService();
		} else if (requestCode == LOCATION_PERMISSION) {
			android.widget.Toast.makeText(this, "Precise location permission is required for GPS", android.widget.Toast.LENGTH_LONG).show();
		}
	}

	@Override
	public void onDestroy() {
		super.onDestroy(); // Always call the superclass method first.

		Log.d(TAG, "onDestroy()");
	}

	@Override
	public boolean onCreateOptionsMenu(Menu menu) {
		// Inflate the menu; this adds items to the action bar if it is present.
		getMenuInflater().inflate(R.menu.activity_main, menu);
		return true;
	}

	public class SlideToStartStop implements SeekBar.OnSeekBarChangeListener {

		int curProgress = 50;
		Activity mActivity;

		public SlideToStartStop(Activity activity) {
			mActivity = activity;			
		}

		@Override
		public void onStopTrackingTouch(SeekBar seekBar) {
			if (seekBar.getProgress() < 5) {
				Intent i = new Intent(MainActivity.this, GPSSvcSrv.class);
				i.setAction("STOP");
				startService(i);
			} else if (seekBar.getProgress() > 95) {
				startGpsService();
			}			
			curProgress = 50;
			seekBar.setProgress(curProgress);			
		}

		@Override
		public void onStartTrackingTouch(SeekBar seekBar) {

		}

		@Override
		public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
			if (Math.abs(curProgress - progress) > 25) {
				seekBar.setProgress(curProgress);
			} else {
				curProgress = seekBar.getProgress();
			}
		}
	}
}
