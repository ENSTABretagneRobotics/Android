package com.example.gpssvcsrv;

import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
//import android.location.GpsStatus;
import android.location.OnNmeaMessageListener;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.Log;

public class GPSSvcSrv extends Service {
	private final static String TAG = "GPSSvcSrv";
	
	protected volatile boolean bStop = true;
	// Service callbacks run on the main thread; retain the worker across service instances.
	private static Thread networkThread;
	private final Handler handler = new Handler();
	private final Object socketLock = new Object();
	private boolean destroyed;
	private int lastStartId;
	private final Runnable retryStart = new Runnable() {
		@Override public void run() {
			if (!destroyed) {
				onStartCommand(new Intent(GPSSvcSrv.this, GPSSvcSrv.class).setAction("START"), 0, lastStartId);
			}
		}
	};

	private NotificationManager nm;

	private PowerManager powerManager;
	private PowerManager.WakeLock sdwl;
	private PowerManager.WakeLock pwl;
	
	private LocationManager locationManager;
	//private GpsStatus.NmeaListener nmeaListener;
	private OnNmeaMessageListener onNmeaMessageListener;
	private LocationListener locationListener;

	long utcMilliTime;
	double latitude;
	double longitude;
	double altitude;
	double speed;
	double bearing;

	private final static int MAX_NB_NMEA_SENTENCES = 32;
	String previousdata[] = new String[MAX_NB_NMEA_SENTENCES];
	String tempdata[] = new String[MAX_NB_NMEA_SENTENCES];
	String latestdata[] = new String[MAX_NB_NMEA_SENTENCES];
	int dataindex = 0;

//	public GPSSvcSrv() {
//		super(TAG);
//		
//		Log.d(TAG, "GPSSvcSrv()");		
//	}

	@Override
	public void onCreate() {
		super.onCreate();
		
		Log.d(TAG, "onCreate()");		
	}

	@Override
	public void onDestroy() {
		destroyed = true;
		handler.removeCallbacks(retryStart);
		stopServer();
		super.onDestroy();
		
		Log.d(TAG, "onDestroy()");
	}

	@Override
	public int onStartCommand(Intent intent, int flags, int startId) {
		nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
		if (intent == null) return START_NOT_STICKY;
		String action = intent.getAction();
		if (action == null) return START_NOT_STICKY;
		lastStartId = startId;
		Log.d(TAG, action);
		if ((bStop)&&(action.equals("START"))) {
			handler.removeCallbacks(retryStart);
			if (networkThread != null && networkThread.isAlive()) {
				handler.postDelayed(retryStart, 25);
				return START_NOT_STICKY;
			}
			networkThread = null;
			if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
				Log.e(TAG, "Precise location permission is required");
				stopSelfResult(startId);
				return START_NOT_STICKY;
			}
			Log.d(TAG, "Starting GPSSvcSrv service");			
			String channel = "gps_service";
			if (Build.VERSION.SDK_INT >= 26) {
				nm.createNotificationChannel(new NotificationChannel(channel, "GPS server", NotificationManager.IMPORTANCE_LOW));
			}
			PendingIntent stopIntent = PendingIntent.getService(this, 0,
					new Intent(this, GPSSvcSrv.class).setAction("STOP"),
					PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
			Notification.Builder builder = Build.VERSION.SDK_INT >= 26
					? new Notification.Builder(this, channel) : new Notification.Builder(this);
			Notification notification = builder.setSmallIcon(R.drawable.ic_launcher)
					.setContentTitle("GPSSvcSrv Service").setContentText("Click to stop")
					.setContentIntent(stopIntent).setOngoing(true).build();
			startForeground(1, notification);

			// Dim screen and prevent CPU sleep...
			powerManager = (PowerManager) getSystemService(Context.POWER_SERVICE);
			sdwl = powerManager.newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK, this
					.getApplication().toString());
			pwl = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, this
					.getApplication().toString());
			sdwl.acquire();
			pwl.acquire();

			// Initialize shared variables.
			for (int i = 0; i < MAX_NB_NMEA_SENTENCES; i++) {
				previousdata[i] = "";
				tempdata[i] = "";
				latestdata[i] = "";
			}
			
			// Get the Location Manager.
			locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);

			// Check if GPS is enabled.
			boolean gpsEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER);
			if (!gpsEnabled) {
				// Allow the user to enable manually GPS.
				enableLocationSettings();
			}

			// Define a listener that responds to NMEA updates. NMEA is the
			// low-level GPS protocol.
			/*nmeaListener = new GpsStatus.NmeaListener() {
				public void onNmeaReceived(long timestamp, String nmea) {
					latestdata[dataindex] = nmea;
					dataindex++;
					dataindex = (dataindex%MAX_NB_NMEA_SENTENCES);
					//Log.d(TAG, nmea);
				}
			};

			// Register the NMEA listener.
			locationManager.addNmeaListener(nmeaListener);*/
			
			onNmeaMessageListener = new OnNmeaMessageListener() {
				public void onNmeaMessage(String nmea, long timestamp) {
					synchronized (latestdata) {
						latestdata[dataindex] = nmea;
						dataindex++;
						dataindex = (dataindex%MAX_NB_NMEA_SENTENCES);
					}
					//Log.d(TAG, nmea);
				}
			};

			// Register the NMEA listener.
			//locationManager.addNmeaListener(Context.getMainExecutor(), onNmeaMessageListener);
			locationManager.addNmeaListener(onNmeaMessageListener);
			

			// Define a listener that responds to location updates.
			locationListener = new LocationListener() {
				public void onLocationChanged(Location location) {
					// Called when a new location is found by the location
					// provider.
				}

				public void onStatusChanged(String provider, int status, Bundle extras) {
				}

				public void onProviderEnabled(String provider) {
				}

				public void onProviderDisabled(String provider) {
				}
			};

			// Register the listener with the Location Manager to receive
			// location updates from GPS.
			locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0, 0, locationListener);

			synchronized (socketLock) {
				bStop = false;
			}
			
			networkThread = new Thread(new Runnable() {
				@Override public void run() {
					timeout = 5;
					srvport = 4001;
					try {
						LaunchSingleCliTCPSrv(srvport, null);
					} finally {
						Log.d(TAG, "Network thread exited");
					}
				}
			}, "GPSSvcSrv network");
			networkThread.start();
			
			Log.d(TAG, "GPSSvcSrv service started");
		} else if (action.equals("STOP")) {
			handler.removeCallbacks(retryStart);
			// User clicked the notification. Need to stop the service.
			Log.d(TAG, "Stopping GPSSvcSrv service");

			stopServer();

			Log.d(TAG, "GPSSvcSrv service stopped");
			stopSelfResult(startId);
		}
		return START_NOT_STICKY;
	}

	@Override
	public IBinder onBind(Intent intent) {
		return null;
	}

	private void enableLocationSettings() {
		Intent settingsIntent = new Intent(
				Settings.ACTION_LOCATION_SOURCE_SETTINGS);
		settingsIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
		startActivity(settingsIntent);
	}

	private void stopServer() {
		ServerSocketChannel server;
		SocketChannel client;
		synchronized (socketLock) {
			if (bStop) return;
			bStop = true;
			server = ssc;
			client = sc;
		}
		if (networkThread != null) networkThread.interrupt();
		if (client != null && client.isOpen()) {
			try { client.shutdownInput(); }
			catch (java.io.IOException e) { if (client.isOpen()) Log.w(TAG, "Error shutting down client input", e); }
			try { client.shutdownOutput(); }
			catch (java.io.IOException e) { if (client.isOpen()) Log.w(TAG, "Error shutting down client output", e); }
		}
		try { if (client != null) client.close(); }
		catch (java.io.IOException e) { Log.e(TAG, "Error closing client socket", e); }
		try { if (server != null) server.close(); }
		catch (java.io.IOException e) { Log.e(TAG, "Error closing server socket", e); }
		locationManager.removeUpdates(locationListener);
		locationManager.removeNmeaListener(onNmeaMessageListener);
		if (pwl != null && pwl.isHeld()) pwl.release();
		if (sdwl != null && sdwl.isHeld()) sdwl.release();
		stopForeground(true);
	}

	public static final int EXIT_SUCCESS = 0;
	public static final int EXIT_FAILURE = 1;
	public static final int EXIT_TIMEOUT = 2;
	public static final int DEFAULT_SOCK_TIMEOUT = 10000;

	// Parameters.
	protected int timeout;
	protected int srvport;

	private ServerSocketChannel ssc;
	private SocketChannel sc;

	public int inittcpsrv(String address, int port, int maxnbcli, int timeout) {

		try {
			ServerSocketChannel server = ServerSocketChannel.open();
			boolean published;
			synchronized (socketLock) {
				published = !bStop;
				if (published) ssc = server;
			}
			if (!published) {
				server.close();
				return EXIT_FAILURE;
			}
			ServerSocket ss = ssc.socket();
			ss.setSoTimeout(timeout); // Would be only for accept...?
			InetSocketAddress isa = new InetSocketAddress(address, port);
			ss.bind(isa, maxnbcli);
		} catch (Exception e) {
			System.out.println("inittcpsrv error : "+e);
			try { ssc.close(); } catch (Exception e2) { }
			return EXIT_FAILURE;
		}

		return EXIT_SUCCESS;
	}

	public int releasetcpsrv() {

		try {
			ssc.close();
		} catch (Exception e) {
			System.out.println("releasetcpsrv error : "+e);
			return EXIT_FAILURE;
		}

		return EXIT_SUCCESS;
	}

	public int disconnectclifromtcpsrv() {

		try {
			//sc.shutdownOutput();
			//sc.shutdownInput();
			sc.close();
		} catch (Exception e) {
			System.out.println("disconnectclifromtcpsrv error : "+e);
			try { sc.close(); } catch (Exception e2) { }
			return EXIT_FAILURE;
		}

		return EXIT_SUCCESS;
	}

	public int waitforclifortcpsrv(int timeout) {

		Selector selector = null;
		int num = 0;

		try {
			selector = Selector.open();

			// Set to non-blocking, so we can use select.
			ssc.configureBlocking(false);
			ssc.register(selector, SelectionKey.OP_ACCEPT);

			Log.d(TAG, "Waiting for TCP client");
			if (timeout != 0) {
				num = selector.select(timeout);
			}
			else {
				num = selector.selectNow();
			}

			selector.close();

			// If we don't have any activity
			if (num == 0) {
				return EXIT_TIMEOUT;
			}

			ServerSocket ss = ssc.socket();
			Socket s = ss.accept();
			SocketChannel client = s.getChannel();
			boolean published;
			synchronized (socketLock) {
				published = !bStop;
				if (published) sc = client;
			}
			if (!published) {
				s.close();
				return EXIT_FAILURE;
			}

			System.out.println("Accepted connection from "+s);
		} catch (Exception e) {
			System.out.println("waitforclifortcpsrv error : "+e);
			try { selector.close(); } catch (Exception e2) { }
			return EXIT_FAILURE;
		}

		return EXIT_SUCCESS;
	}

	public int LaunchSingleCliTCPSrv(int port, Object param) {

		int iResult = EXIT_FAILURE;		

		if (inittcpsrv("0.0.0.0", port, 1, DEFAULT_SOCK_TIMEOUT) != EXIT_SUCCESS)
		{
			return EXIT_FAILURE;
		}

		while (!bStop)
		{			
			iResult = waitforclifortcpsrv(DEFAULT_SOCK_TIMEOUT);						
			switch (iResult)
			{
			case EXIT_SUCCESS:
				if (handlecli(param) != EXIT_SUCCESS) {
					System.out.println("LaunchSingleCliTCPSrv warning : Error while communicating with a client. ");
				}
				if (disconnectclifromtcpsrv() != EXIT_SUCCESS) {
					System.out.println("LaunchSingleCliTCPSrv warning : Error disconnecting a client. ");
				}
				break;
			case EXIT_TIMEOUT:
				break;
			default:
				releasetcpsrv();
				return EXIT_FAILURE;
			}
		}

		if (releasetcpsrv() != EXIT_SUCCESS)
		{
			return EXIT_FAILURE;
		}

		return EXIT_SUCCESS;
	}	

	public int handlecli(Object param) {

		Selector selector = null;
		int num = 0;

		while (!bStop) {
			try {					
				selector = Selector.open();

				// Set to non-blocking, so we can use select.
				sc.configureBlocking(false);
				sc.register(selector, SelectionKey.OP_WRITE);

				num = selector.select(timeout);

				selector.close();

				if (num != 0) {
					// Reset to blocking, so we can use blocking reads and writes.
					sc.configureBlocking(true);
					Socket s = sc.socket();

					s.setSoTimeout(DEFAULT_SOCK_TIMEOUT);

					int j0;
					synchronized (latestdata) {
						j0 = dataindex;
						System.arraycopy(latestdata, 0, tempdata, 0, MAX_NB_NMEA_SENTENCES);
					}
					for (int i = 0; i < MAX_NB_NMEA_SENTENCES; i++) {
						int j = (j0+i)%MAX_NB_NMEA_SENTENCES;
						if (tempdata[j].compareTo(previousdata[j]) != 0) {					
							previousdata[j] = tempdata[j];
							s.getOutputStream().write(tempdata[j].getBytes("UTF-8"));
						}
					}

					try {
						Thread.sleep(50);
					} catch (InterruptedException e) {
					}
				}			
			} catch (Exception e) {
				System.out.println("handlecli error : "+e+". ");
				try { selector.close(); } catch (Exception e2) { }
				return EXIT_FAILURE;
			}
		}

		try { selector.close(); } catch (Exception e2) { }
		return EXIT_SUCCESS;
	}	
}
