package com.example.gpssvcsrv;

import android.app.Activity;
import android.annotation.TargetApi;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

final class PermissionCompat {
	static boolean hasPermission(Context context, String permission) {
		return Build.VERSION.SDK_INT < 23 || Api23.hasPermission(context, permission);
	}

	static void requestPermissions(Activity activity, String[] permissions, int requestCode) {
		if (Build.VERSION.SDK_INT < 23) {
			throw new IllegalStateException("Runtime permissions are unavailable before API 23");
		}
		Api23.requestPermissions(activity, permissions, requestCode);
	}

	@TargetApi(23)
	private static final class Api23 {
		static boolean hasPermission(Context context, String permission) {
			return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
		}

		static void requestPermissions(Activity activity, String[] permissions, int requestCode) {
			activity.requestPermissions(permissions, requestCode);
		}
	}
}
