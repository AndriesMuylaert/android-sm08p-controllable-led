package be.sm08p.ledbridge;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;

import java.io.File;
import java.io.IOException;

/** Keeps the API running in the background, also with the screen off. */
public class LedService extends Service {
    private static final String TAG = "LedBridge";
    private static final String CHANNEL = "bridge";

    /** Only used by our own activity, on the main thread. */
    static LedService instance;

    private Settings settings;
    private LedController led;
    private ApiServer server;
    private String serverError;
    private String ledError;
    private PowerManager.WakeLock wakeLock;
    private WifiManager.WifiLock wifiLock;

    static void start(Context context) {
        Intent intent = new Intent(context, LedService.class);
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                // Reflection, so the app also builds against an older SDK.
                Context.class.getMethod("startForegroundService", Intent.class).invoke(context, intent);
            } catch (ReflectiveOperationException e) {
                Log.e(TAG, "Cannot start service", e);
            }
        } else {
            context.startService(intent);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        startForeground(1, buildNotification());
        settings = new Settings(this);
        led = new LedController(new File(LedController.DEFAULT_DIR), settings.on(), settings.color(),
                settings.swapRedGreen(), new LedController.Listener() {
            @Override
            public void onChanged(boolean on, LedColor color) {
                settings.setState(on, color);
            }
        });
        try {
            led.reapply();
        } catch (IOException e) {
            ledError = e.getMessage();
            Log.e(TAG, "Cannot write to the LED", e);
        }
        acquireLocks();
        restartServer();
        instance = this;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        instance = null;
        if (server != null) {
            server.stop();
        }
        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
        }
        if (wifiLock != null && wifiLock.isHeld()) {
            wifiLock.release();
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    void restartServer() {
        if (server != null) {
            server.stop();
            server = null;
        }
        serverError = null;
        try {
            server = new ApiServer(settings.port(), settings.key(), settings.deviceId(),
                    versionName(), led);
        } catch (IOException e) {
            serverError = e.getMessage();
            Log.e(TAG, "Cannot open port " + settings.port(), e);
        }
    }

    /** Null means everything works. */
    String problem() {
        if (serverError != null) {
            return "Cannot open port " + settings.port() + ": " + serverError;
        }
        return ledError == null ? null : "Cannot control the LED: " + ledError;
    }

    boolean isOn() {
        return led.isOn();
    }

    LedColor getColor() {
        return led.getColor();
    }

    void set(Boolean on, LedColor color) {
        try {
            led.set(on, color);
            ledError = null;
        } catch (IOException e) {
            ledError = e.getMessage();
        }
    }

    void setSwapRedGreen(boolean swap) {
        settings.setSwapRedGreen(swap);
        try {
            led.setSwapRedGreen(swap);
            ledError = null;
        } catch (IOException e) {
            ledError = e.getMessage();
        }
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return "?";
        }
    }

    private void acquireLocks() {
        PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "sm08p:led");
        wakeLock.acquire();
        WifiManager wifi = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
        if (wifi != null) {
            wifiLock = wifi.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "sm08p:led");
            wifiLock.acquire();
        }
    }

    private Notification buildNotification() {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        Notification.Builder builder = null;
        if (Build.VERSION.SDK_INT >= 26) {
            builder = channelBuilder();
        }
        if (builder == null) {
            builder = new Notification.Builder(this);
            builder.setPriority(Notification.PRIORITY_LOW);
        }
        return builder.setContentTitle(getString(R.string.app_name))
                .setContentText("Ready for Home Assistant")
                .setSmallIcon(R.drawable.ic_notification)
                .setContentIntent(open)
                .setOngoing(true)
                .build();
    }

    /** Android 8 and later need a notification channel. */
    private Notification.Builder channelBuilder() {
        try {
            Class<?> channelClass = Class.forName("android.app.NotificationChannel");
            Object channel = channelClass
                    .getConstructor(String.class, CharSequence.class, int.class)
                    .newInstance(CHANNEL, "LED bridge", 2 /* IMPORTANCE_LOW: no sound */);
            NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            NotificationManager.class.getMethod("createNotificationChannel", channelClass)
                    .invoke(manager, channel);
            return Notification.Builder.class.getConstructor(Context.class, String.class)
                    .newInstance(this, CHANNEL);
        } catch (ReflectiveOperationException e) {
            Log.e(TAG, "Cannot create notification channel", e);
            return null;
        }
    }
}
