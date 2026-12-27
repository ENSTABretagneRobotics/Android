package com.example.aslogger;

import android.content.Context;
import android.content.Intent;
import android.annotation.TargetApi;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import java.io.File;

final class AllFilesAccessCompat {
	static boolean isGranted(Context context) {
		return Build.VERSION.SDK_INT < 30 || Api30.isGranted(context);
	}

	static Intent createSettingsIntent(Context context) {
		if (Build.VERSION.SDK_INT < 30) {
			throw new IllegalStateException("All-files access is unavailable before API 30");
		}
		return Api30.createSettingsIntent(context);
	}

	static File getDownloadsDirectory() {
		return Build.VERSION.SDK_INT >= 8
				? Api8.getDownloadsDirectory()
				: new File(Environment.getExternalStorageDirectory(), "Download");
	}

	@TargetApi(8)
	private static final class Api8 {
		static File getDownloadsDirectory() {
			return Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
		}
	}

	@TargetApi(30)
	private static final class Api30 {
		static boolean isGranted(Context context) {
			return Environment.isExternalStorageManager();
		}

		static Intent createSettingsIntent(Context context) {
			return new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
					Uri.parse("package:" + context.getPackageName()));
		}
	}
}
