package com.example.aslogger;

import android.annotation.TargetApi;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.os.Build;
import android.widget.RemoteViews;

final class ServiceNotificationCompat {
	static Notification create(Context context, PendingIntent stopIntent) {
		if (Build.VERSION.SDK_INT >= 26) return Api26.create(context, stopIntent);
		if (Build.VERSION.SDK_INT >= 11) return Api11.create(context, stopIntent);
		Notification notification = new Notification(R.drawable.ic_launcher,
				"ASLogger recording", System.currentTimeMillis());
		RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.notification_legacy);
		views.setTextViewText(R.id.notification_title, "ASLogger recording");
		views.setTextViewText(R.id.notification_text, "Tap to stop");
		notification.contentView = views;
		notification.contentIntent = stopIntent;
		notification.flags |= Notification.FLAG_ONGOING_EVENT;
		return notification;
	}

	static int stopIntentFlags() {
		return Build.VERSION.SDK_INT >= 23 ? Api23.flags() : PendingIntent.FLAG_UPDATE_CURRENT;
	}

	@TargetApi(11)
	private static final class Api11 {
		static Notification create(Context context, PendingIntent stopIntent) {
			return new Notification.Builder(context).setSmallIcon(R.drawable.ic_launcher)
					.setContentTitle("ASLogger recording").setContentText("Tap to stop")
					.setContentIntent(stopIntent).setOngoing(true).getNotification();
		}
	}

	@TargetApi(23)
	private static final class Api23 {
		static int flags() {
			return PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
		}
	}

	@TargetApi(26)
	private static final class Api26 {
		static Notification create(Context context, PendingIntent stopIntent) {
			NotificationManager manager = (NotificationManager)
					context.getSystemService(Context.NOTIFICATION_SERVICE);
			manager.createNotificationChannel(new NotificationChannel("recording",
					"ASLogger recording", NotificationManager.IMPORTANCE_LOW));
			return new Notification.Builder(context, "recording")
					.setSmallIcon(R.drawable.ic_launcher).setContentTitle("ASLogger recording")
					.setContentText("Tap to stop").setContentIntent(stopIntent)
					.setOngoing(true).build();
		}
	}
}
