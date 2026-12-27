package com.example.ahrssvcsrv;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.NotificationChannel;
import android.annotation.TargetApi;
import android.app.PendingIntent;
import android.content.Context;
import android.os.Build;
import android.widget.RemoteViews;

final class ServiceNotificationCompat {
	static Notification create(Context context, String channelId, String channelName,
			String title, String text, PendingIntent contentIntent) {
		if (Build.VERSION.SDK_INT >= 26) {
			return Api26.create(context, channelId, channelName, title, text, contentIntent);
		}
		if (Build.VERSION.SDK_INT >= 11) {
			return Api11.create(context, title, text, contentIntent);
		}
		return Api5.create(context, title, text, contentIntent);
	}

	static int stopIntentFlags() {
		return Build.VERSION.SDK_INT >= 23
				? Api23.stopIntentFlags()
				: PendingIntent.FLAG_UPDATE_CURRENT;
	}

	private static final class Api5 {
		static Notification create(Context context, String title, String text,
				PendingIntent contentIntent) {
			Notification notification = new Notification(R.drawable.ic_launcher, text,
					System.currentTimeMillis());
			RemoteViews contentView = new RemoteViews(context.getPackageName(),
					R.layout.notification_legacy);
			contentView.setTextViewText(R.id.notification_title, title);
			contentView.setTextViewText(R.id.notification_text, text);
			notification.contentIntent = contentIntent;
			notification.contentView = contentView;
			notification.flags |= Notification.FLAG_ONGOING_EVENT;
			return notification;
		}
	}

	@TargetApi(11)
	private static final class Api11 {
		static Notification create(Context context, String title, String text,
				PendingIntent contentIntent) {
			return new Notification.Builder(context).setSmallIcon(R.drawable.ic_launcher)
					.setContentTitle(title).setContentText(text).setContentIntent(contentIntent)
					.setOngoing(true).getNotification();
		}
	}

	@TargetApi(23)
	private static final class Api23 {
		static int stopIntentFlags() {
			return PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
		}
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
