package com.glimmer.filter;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Surface;
import android.widget.Toast;

/** Foreground service that owns the screen capture of the chosen app. */
public class FilterService extends Service {

    static final String ACTION_START = "com.glimmer.filter.START";
    static final String ACTION_STOP = "com.glimmer.filter.STOP";
    static final String EXTRA_RESULT_CODE = "rc";
    static final String EXTRA_DATA = "data";
    private static final String CHANNEL = "glimmer";

    static volatile FilterService instance;

    private final Handler main = new Handler(Looper.getMainLooper());
    private MediaProjection projection;
    private VirtualDisplay display;
    private Surface surface;
    private boolean active;

    static boolean isRunning() {
        return instance != null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || ACTION_STOP.equals(intent.getAction())) {
            shutdown();
            return START_NOT_STICKY;
        }
        if (!ACTION_START.equals(intent.getAction()) || projection != null) {
            return START_NOT_STICKY;
        }

        createChannel();
        Intent stop = new Intent(this, FilterService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 0, stop, PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentTitle("Glimmer is running")
                .setContentText("Filtering Roblox. Tap Stop to turn it off.")
                .addAction(new Notification.Action.Builder(null, "Stop", stopPi).build())
                .setOngoing(true)
                .build();
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);

        int resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0);
        Intent data = intent.getParcelableExtra(EXTRA_DATA, Intent.class);
        FilterAccessibilityService a11y = FilterAccessibilityService.instance;
        if (data == null || a11y == null) {
            Toast.makeText(this, "Turn on the Glimmer accessibility service first.", Toast.LENGTH_LONG).show();
            shutdown();
            return START_NOT_STICKY;
        }

        MediaProjectionManager mpm = getSystemService(MediaProjectionManager.class);
        projection = mpm.getMediaProjection(resultCode, data);
        // Android 14 requires the callback to be registered before creating a display.
        projection.registerCallback(new MediaProjection.Callback() {
            @Override
            public void onStop() {
                main.post(FilterService.this::shutdown);
            }
        }, main);
        instance = this;
        Saver.start(this);
        a11y.startOverlay();
        return START_NOT_STICKY;
    }

    /** The overlay's surface is ready (or resized); (re)connect the capture to it. */
    void attach(Surface s, int w, int h) {
        if (projection == null) return;
        surface = s;
        int dpi = getResources().getDisplayMetrics().densityDpi;
        if (display == null) {
            display = projection.createVirtualDisplay("glimmer", w, h, dpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    active ? s : null, null, null);
        } else {
            display.resize(w, h, dpi);
            if (active) display.setSurface(s);
        }
    }

    /** Only capture and render while Roblox is actually in front. */
    void setActive(boolean a) {
        active = a;
        if (display != null) display.setSurface(a ? surface : null);
    }

    private void shutdown() {
        active = false;
        if (display != null) { display.release(); display = null; }
        if (projection != null) {
            try { projection.stop(); } catch (RuntimeException ignored) {}
            projection = null;
        }
        FilterAccessibilityService a11y = FilterAccessibilityService.instance;
        if (a11y != null) a11y.stopOverlay();
        Saver.stop(this);
        instance = null;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        if (instance == this) shutdown();
        super.onDestroy();
    }

    private void createChannel() {
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Glimmer", NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
