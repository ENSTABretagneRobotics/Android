package com.example.gpssvcsrv;

import android.annotation.SuppressLint;
import android.location.LocationManager;
import android.os.Build;
import android.annotation.TargetApi;

final class NmeaListenerCompat {
	interface Callback {
		void onNmeaMessage(String nmea, long timestamp);
	}

	private final LocationManager locationManager;
	private final Object listener;

	private NmeaListenerCompat(LocationManager locationManager, Object listener) {
		this.locationManager = locationManager;
		this.listener = listener;
	}

	static NmeaListenerCompat register(LocationManager locationManager, Callback callback) {
		Object listener = Build.VERSION.SDK_INT >= 24
				? Api24.register(locationManager, callback)
				: Legacy.register(locationManager, callback);
		return new NmeaListenerCompat(locationManager, listener);
	}

	boolean isRegistered() {
		return listener != null;
	}

	@SuppressLint("MissingPermission")
	void unregister() {
		if (listener == null) return;
		if (Build.VERSION.SDK_INT >= 24) {
			Api24.unregister(locationManager, listener);
		} else {
			Legacy.unregister(locationManager, listener);
		}
	}

	private static final class Legacy {
		@SuppressLint("MissingPermission")
		static Object register(LocationManager manager, final Callback callback) {
			android.location.GpsStatus.NmeaListener listener =
					new android.location.GpsStatus.NmeaListener() {
				@Override
				public void onNmeaReceived(long timestamp, String nmea) {
					callback.onNmeaMessage(nmea, timestamp);
				}
			};
			return manager.addNmeaListener(listener) ? listener : null;
		}

		@SuppressLint("MissingPermission")
		static void unregister(LocationManager manager, Object listener) {
			manager.removeNmeaListener((android.location.GpsStatus.NmeaListener) listener);
		}
	}

	@TargetApi(24)
	private static final class Api24 {
		@SuppressLint("MissingPermission")
		static Object register(LocationManager manager, final Callback callback) {
			android.location.OnNmeaMessageListener listener =
					new android.location.OnNmeaMessageListener() {
				@Override
				public void onNmeaMessage(String nmea, long timestamp) {
					callback.onNmeaMessage(nmea, timestamp);
				}
			};
			return manager.addNmeaListener(listener) ? listener : null;
		}

		@SuppressLint("MissingPermission")
		static void unregister(LocationManager manager, Object listener) {
			manager.removeNmeaListener((android.location.OnNmeaMessageListener) listener);
		}
	}
}
