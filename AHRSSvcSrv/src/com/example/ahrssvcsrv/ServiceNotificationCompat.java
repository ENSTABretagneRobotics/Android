package com.example.ahrssvcsrv;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.NotificationChannel;
import android.annotation.TargetApi;
import android.app.PendingIntent;
import android.content.Context;
import android.os.Build;

final class ServiceNotificationCompat {
	static Notification create(Context context, String channelId, String channelName,
			String title, String text, PendingIntent contentIntent) {
		if (Build.VERSION.SDK_INT >= 26) {
			return Api26.create(context, channelId, channelName, title, text, contentIntent);
		}
		return new Notification.Builder(context).setSmallIcon(R.drawable.ic_launcher)
				.setContentTitle(title).setContentText(text).setContentIntent(contentIntent)
				.setOngoing(true).build();
	}

	@TargetApi(26)
	private static final class Api26 {
		static Notification create(Context context, String channelId, String channelName,
				String title, String text, PendingIntent contentIntent) {
			NotificationManager manager = (NotificationManager)
					context.getSystemService(Context.NOTIFICATION_SERVICE);
			manager.createNotificationChannel(new NotificationChannel(channelId, channelName,
					NotificationManager.IMPORTANCE_LOW));
			return new Notification.Builder(context, channelId)
					.setSmallIcon(R.drawable.ic_launcher).setContentTitle(title)
					.setContentText(text).setContentIntent(contentIntent).setOngoing(true).build();
		}
	}
}
