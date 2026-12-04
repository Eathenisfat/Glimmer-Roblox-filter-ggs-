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
    static final String ACTION_CLIP = "com.glimmer.filter.CLIP";
    static final String ACTION_SHOT = "com.glimmer.filter.SHOT";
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
        if (ACTION_CLIP.equals(intent.getAction()) || ACTION_SHOT.equals(intent.getAction())) {
            if (projection == null) {
                // The filter isn't running (old notification or tile): nothing to save.
                toast("Start the Glimmer filter first.");
                if (instance != this) stopSelf();
                return START_NOT_STICKY;
            }
            if (ACTION_CLIP.equals(intent.getAction())) clipNow(true); else shotNow();
            return START_NOT_STICKY;
        }
        if (!ACTION_START.equals(intent.getAction()) || projection != null) {
            return START_NOT_STICKY;
        }

        createChannel();
        Intent stop = new Intent(this, FilterService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 0, stop, PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder nb = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentTitle("Glimmer is running")
                .setContentText("Expand this to use Clip, Screenshot or Stop.")
                .setStyle(new Notification.BigTextStyle().bigText(
                        "Clip saves the last seconds of play. Screenshot saves the current frame. "
                        + "Neither includes the notification bar."))
                .setContentIntent(PendingIntent.getActivity(this, 3,
                        new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        PendingIntent.FLAG_IMMUTABLE))
                .setOngoing(true);
        if (Prefs.clip) {
            nb.addAction(new Notification.Action.Builder(null, "Clip",
                    PendingIntent.getService(this, 1,
                            new Intent(this, FilterService.class).setAction(ACTION_CLIP),
                            PendingIntent.FLAG_IMMUTABLE)).build());
        }
        {
            nb.addAction(new Notification.Action.Builder(null, "Screenshot",
                    PendingIntent.getService(this, 2,
                            new Intent(this, FilterService.class).setAction(ACTION_SHOT),
                            PendingIntent.FLAG_IMMUTABLE)).build());
        }
        nb.addAction(new Notification.Action.Builder(null, "Stop", stopPi).build());
        Notification n = nb.build();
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
            private boolean firstVisibility = true;

            /**
             * Android reports whether the captured content is on screen. Right after you pick,
             * Glimmer is in front, so a single-app capture of Roblox is NOT visible. If Android
             * says it is visible while Glimmer is in front, you shared the entire screen, which
             * would make the filter capture itself (a smeared mirror-in-a-mirror picture).
             */
            @Override
            public void onCapturedContentVisibilityChanged(boolean visible) {
                boolean first = firstVisibility;
                firstVisibility = false;
                if (!first || !visible) return;
                main.postDelayed(() -> {
                    FilterAccessibilityService a = FilterAccessibilityService.instance;
                    String front = a != null ? a.frontPackage() : null;
                    DebugLog.log("Capture visible at start, app in front: " + front);
                    if (getPackageName().equals(front)) {
                        DebugLog.log("Looks like the entire screen was shared; stopping");
                        Toast.makeText(FilterService.this, "You shared the entire screen. Start again "
                                + "and pick \"A single app\", then Roblox.", Toast.LENGTH_LONG).show();
                        shutdown();
                    }
                }, 300);
            }

            @Override
            public void onStop() {
                DebugLog.log("Android stopped the screen capture");
                main.post(FilterService.this::shutdown);
            }
        }, main);
        instance = this;
        DebugLog.log("Filter started (clips " + (Prefs.clip ? "on" : "off") + ")");
        if (Prefs.clip) {
            ClipRecorder cr = new ClipRecorder(Prefs.clipSecs);
            try {
                cr.startAudio(this, projection);
            } catch (Exception e) {
                Toast.makeText(this, "Clips will have no sound: " + e.getMessage(), Toast.LENGTH_LONG).show();
                DebugLog.log("Clip audio failed: " + e);
            }
            ClipRecorder.current = cr;
        }
        GlRenderer.shotSink = this::saveScreenshots;
        if (Prefs.sound) Feedback.preload();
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
        boolean changed = a != active;
        active = a;
        ClipRecorder cr = ClipRecorder.current;
        if (changed && cr != null) {
            if (a) cr.requestKeyFrame(); else cr.reset();
        }
        if (display != null) display.setSurface(a ? surface : null);
    }

    /** Stop everything (used when the accessibility service is turned off). */
    void stopNow() {
        main.post(this::shutdown);
    }

    private void shutdown() {
        if (instance == this) DebugLog.log("Filter stopped");
        active = false;
        if (display != null) { display.release(); display = null; }
        if (projection != null) {
            try { projection.stop(); } catch (RuntimeException ignored) {}
            projection = null;
        }
        FilterAccessibilityService a11y = FilterAccessibilityService.instance;
        if (a11y != null) a11y.stopOverlay();
        Saver.stop(this);
        ClipRecorder cr = ClipRecorder.current;
        if (cr != null) {
            ClipRecorder.current = null;
            // Stopping the recorder can take a second; don't freeze the app while it does.
            new Thread(cr::stop, "glimmer-clip-stop").start();
        }
        GlRenderer.shotSink = null;
        instance = null;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        if (instance == this) shutdown();
        super.onDestroy();
    }

    /** Save the last stretch of gameplay (called from the in-game button or the notification). */
    void clipNow() { clipNow(false); }

    /**
     * @param fromNotification the notification bar was pulled down to tap this, so end the clip
     *     a couple of seconds earlier (and before the bar opened) instead of at the latest frame.
     */
    void clipNow(boolean fromNotification) {
        ClipRecorder cr = ClipRecorder.current;
        if (cr == null) {
            toast("Clipping is off. Turn it on in Glimmer and restart the filter.");
            return;
        }
        toast("Saving clip...");
        long trimUs = 0;
        if (fromNotification) {
            long nowUs = System.nanoTime() / 1000;
            trimUs = 2_000_000L; // go back a couple of seconds
            long opened = FilterAccessibilityService.shadeOpenedUs;
            if (opened > 0) trimUs = Math.max(trimUs, nowUs - (opened - 1_000_000L));
        }
        DebugLog.log("Clip requested" + (fromNotification ? " from notification/tile" : ""));
        cr.save(this, Prefs.clipSecs, trimUs, (ok, msg) -> {
            DebugLog.log("Clip: " + msg);
            toast(msg);
            if (ok) Feedback.saved(this, true);
        });
    }

    void shotNow() {
        if (!active) { toast("Open Roblox first."); return; }
        FilterAccessibilityService a = FilterAccessibilityService.instance;
        if (a != null) a.requestShot();
    }

    /** @param raw the same frame without the filter, or null if that option is off. */
    private void saveScreenshots(android.graphics.Bitmap filtered, android.graphics.Bitmap raw) {
        new Thread(() -> {
            boolean ok = saveImage(filtered, "");
            if (raw != null) ok &= saveImage(raw, "_original");
            if (ok) {
                toast(raw != null ? "Saved filtered + original to Pictures/Glimmer"
                        : "Screenshot saved to Pictures/Glimmer");
                Feedback.saved(this, false);
            } else {
                toast("Couldn't save the screenshot.");
            }
        }, "glimmer-shot").start();
    }

    private boolean saveImage(android.graphics.Bitmap bmp, String suffix) {
        android.net.Uri uri = MediaOut.createImage(this, suffix);
        if (uri == null) { bmp.recycle(); return false; }
        boolean ok = false;
        try (java.io.OutputStream os = getContentResolver().openOutputStream(uri)) {
            bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, os);
            ok = true;
        } catch (Exception e) {
            DebugLog.log("Screenshot save failed: " + e);
        }
        if (ok) {
            try { MediaOut.publish(this, uri); } catch (RuntimeException e) { ok = false; }
        }
        if (!ok) MediaOut.discard(this, uri);
        bmp.recycle();
        return ok;
    }

    private void toast(String msg) {
        main.post(() -> Toast.makeText(this, msg, Toast.LENGTH_SHORT).show());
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
