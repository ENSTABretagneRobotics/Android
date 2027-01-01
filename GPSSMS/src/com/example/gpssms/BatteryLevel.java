package com.example.gpssms;

import android.annotation.TargetApi;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;
import android.util.Log;

final class BatteryLevel {
	static int get(Context context) {
		try {
			Intent intent = context.registerReceiver(null, new IntentFilter(
					Intent.ACTION_BATTERY_CHANGED));
			if (intent != null) {
				int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
				int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
				if (level >= 0 && scale > 0 && level <= scale) {
					return (int) (level * 100.0 / (double) scale);
				}
			}
			Log.w("GPSSMS", "Battery broadcast missing or invalid");
		} catch (RuntimeException e) {
			Log.w("GPSSMS", "Unable to read battery broadcast", e);
		}

		if (Build.VERSION.SDK_INT >= 21) {
			try {
				int capacity = Api21.getCapacity(context);
				if (capacity >= 0 && capacity <= 100) {
					return capacity;
				}
				Log.w("GPSSMS", "Battery capacity unavailable or invalid");
			} catch (RuntimeException e) {
				Log.w("GPSSMS", "Unable to read battery capacity", e);
			}
		}
		return -1;
	}

	@TargetApi(21)
	private static final class Api21 {
		static int getCapacity(Context context) {
			BatteryManager manager = (BatteryManager) context.getSystemService(
					Context.BATTERY_SERVICE);
			return manager == null ? -1
					: manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
		}
	}
}
