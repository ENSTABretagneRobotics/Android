package com.example.gpssms;

import android.os.BatteryManager;
import android.annotation.TargetApi;

final class BatteryCompat {
	static int getCapacity(BatteryManager batteryManager) {
		return Api21.getCapacity(batteryManager);
	}

	@TargetApi(21)
	private static final class Api21 {
		static int getCapacity(BatteryManager batteryManager) {
			return batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
		}
	}
}
