package com.glimmer.filter;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.graphics.drawable.GradientDrawable;
import android.opengl.GLSurfaceView;
import android.os.Handler;
import android.os.Looper;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

/**
 * Hosts the filter overlay. An accessibility overlay window is "trusted", so
 * touches pass straight through it to the game underneath.
 */
public class FilterAccessibilityService extends AccessibilityService {

    static volatile FilterAccessibilityService instance;

    private final Handler main = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private GLSurfaceView glView;
    private GlRenderer renderer;
    private WindowManager.LayoutParams params;
    private boolean robloxInFront;
    /** The notification shade / quick settings is pulled down over Roblox. */
    private boolean shadeOpen;
    /** When the shade opened, on the same clock as ClipRecorder timestamps (microseconds). */
    static volatile long shadeOpenedUs;
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (glView == null) return;
            android.view.accessibility.AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null) {
                CharSequence p = root.getPackageName();
                if (p != null) evaluate(p.toString(), true);
            }
            main.postDelayed(this, 400);
        }
    };

    // Stats overlay
    private LinearLayout controls;
    private WindowManager.LayoutParams controlsParams;
    private TextView hudView;
    private WindowManager.LayoutParams hudParams;
    private long hudLastTick;
    private int hudLastFrames;
    private int hudFps;
    private long playedMs;
    /** Built only while "Guess stutter causes" is on. */
    private PlayContext playContext;
    private final Runnable hudTick = new Runnable() {
        @Override public void run() {
            if (hudView == null) return;
            updateHud();
            main.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        DebugLog.init(this);
        Prefs.load(this);
        DebugLog.log("Accessibility service connected");
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence pkg = event.getPackageName();
        if (pkg == null) return;
        if (pkg.toString().equals(getPackageName())) {
            // Our own overlay windows fire events too; only the app screen itself counts.
            CharSequence cls = event.getClassName();
            if (cls == null || !cls.toString().endsWith("MainActivity")) return;
        }
        if (pkg.toString().equals(SYSTEMUI)) {
            // System UI also shows the volume slider and pop-up notifications. Those are not the
            // notification bar, so only treat it as the bar if System UI actually takes over the
            // screen (becomes the active window). Check a few times: focus can move a bit late.
            if (!robloxInFront) return;
            CharSequence cls = event.getClassName();
            String c = cls == null ? "" : cls.toString().toLowerCase(java.util.Locale.US);
            if (c.contains("volume")) {
                DebugLog.log("ignored volume panel");
                return;
            }
            sysuiEventUs = System.nanoTime() / 1000;
            main.removeCallbacks(shadeCheck);
            shadeChecks = 0;
            main.post(shadeCheck);
            return;
        }
        evaluate(pkg.toString(), false);
    }

    private static final String SYSTEMUI = "com.android.systemui";
    private long sysuiEventUs;
    private int shadeChecks;
    private final Runnable shadeCheck = new Runnable() {
        @Override public void run() {
            if (glView == null || !robloxInFront || shadeOpen) return;
            android.view.accessibility.AccessibilityNodeInfo root = getRootInActiveWindow();
            CharSequence p = root != null ? root.getPackageName() : null;
            if (p != null && SYSTEMUI.equals(p.toString())) {
                evaluate(SYSTEMUI, false);
                if (shadeOpen) shadeOpenedUs = sysuiEventUs; // when it started opening
                return;
            }
            if (++shadeChecks < 3) {
                main.postDelayed(this, 150);
            } else {
                DebugLog.log("System UI popup (not the notification bar), filter stays on");
            }
        }
    };

    /**
     * Works out what is on top. The notification shade is not "leaving Roblox": the capture
     * keeps running (it only ever contains Roblox, never the shade), but the filter overlay
     * is hidden so you can use the shade.
     */
    private int pendFront = -1, pendShade = -1, pendCount;

    private void evaluate(String p, boolean fromPoll) {
        if (IgnoredApps.isIgnored(p)) return; // e.g. Game Mode's panel: not a different app
        boolean front = robloxInFront, shade = shadeOpen;
        if (p.equals(getPackageName())) {
            if (fromPoll) return; // our overlays are not "the app on top"
            front = false; shade = false;
        } else if (p.equals(Prefs.TARGET_PACKAGE)) {
            front = true; shade = false;
        } else if (p.equals(SYSTEMUI)) {
            if (front) shade = true;
        } else if (!p.contains("inputmethod") && !p.contains("keyboard")) {
            front = false; shade = false;
        }
        if (front == robloxInFront && shade == shadeOpen) { pendCount = 0; return; }
        if (fromPoll) {
            // Polling is noisy: act only when the same new answer comes twice in a row.
            int f = front ? 1 : 0, s2 = shade ? 1 : 0;
            if (f == pendFront && s2 == pendShade) pendCount++; else { pendFront = f; pendShade = s2; pendCount = 1; }
            if (pendCount < 2) {
                DebugLog.log("poll saw " + p + " (waiting for a 2nd match)");
                return;
            }
        }
        pendCount = 0;
        DebugLog.log((fromPoll ? "poll" : "event") + " " + p + " -> roblox " + (front ? "IN FRONT" : "not in front")
                + (shade ? ", notification bar open" : "") + " => filter " + ((front && !shade) ? "SHOWN" : "HIDDEN"));
        if (shade && !shadeOpen) shadeOpenedUs = System.nanoTime() / 1000;
        if (!shade) shadeOpenedUs = 0;
        robloxInFront = front;
        shadeOpen = shade;
        applyVisibility();
    }

    /** Package of the app on top right now, or null if unknown. */
    String frontPackage() {
        android.view.accessibility.AccessibilityNodeInfo root = getRootInActiveWindow();
        CharSequence p = root != null ? root.getPackageName() : null;
        return p != null ? p.toString() : null;
    }

    /** Take one filtered screenshot (works with the shade open: it grabs Roblox's own frame). */
    void requestShot() {
        main.post(() -> {
            GlRenderer.shotRequested = true;
            if (glView != null) glView.requestRender();
        });
    }

    @Override
    public void onInterrupt() {}

    @Override
    public void onDestroy() {
        DebugLog.log("Accessibility service turned off");
        stopOverlay();
        instance = null;
        // Without the overlay the filter can't show anything, so stop the capture too.
        FilterService s = FilterService.instance;
        if (s != null) s.stopNow();
        super.onDestroy();
    }

    void startOverlay() {
        main.post(() -> {
            if (glView != null) return;
            wm = (WindowManager) getSystemService(WINDOW_SERVICE);
            glView = new GLSurfaceView(this);
            glView.setEGLContextClientVersion(2);
            glView.setEGLConfigChooser(new RecordableChooser());
            glView.setPreserveEGLContextOnPause(true);
            renderer = new GlRenderer(glView, (surface, w, h, releaseOld) -> main.post(() -> {
                FilterService s = FilterService.instance;
                if (s != null) s.attach(surface, w, h);
                if (releaseOld != null) releaseOld.run();   // only now that the capture uses the new one
            }));
            glView.setRenderer(renderer);
            glView.setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);
            final float scale = Prefs.QUALITY_SCALE[Prefs.quality];
            if (scale < 1f) {
                // Draw at a lower resolution; the screen stretches it back up. Less work for the GPU.
                glView.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                    int w = r - l, h = b - t;
                    if (w <= 0 || h <= 0 || (w == or - ol && h == ob - ot)) return;
                    glView.getHolder().setFixedSize(Math.max(1, Math.round(w * scale)),
                            Math.max(1, Math.round(h * scale)));
                });
            }
            DebugLog.log("Overlay started, quality " + Prefs.QUALITY_NAMES[Prefs.quality]);

            params = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                            | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                    PixelFormat.TRANSLUCENT);
            params.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            params.alpha = 0f; // hidden until Roblox is in front
            wm.addView(glView, params);
            playedMs = 0;
            GlRenderer.shotRequested = false; // forget any request left from a previous session
            Sessions.begin(this);
            addHud();
            addControls();
            main.removeCallbacks(poll);
            main.postDelayed(poll, 400);
            applyVisibility();
        });
    }

    void stopOverlay() {
        main.post(() -> {
            if (glView != null) {
                DebugLog.log("Overlay stopped");
                Sessions.end(this);
                FrameTimer.setActive(false);
            }
            if (glView != null && wm != null) {
                try { wm.removeView(glView); } catch (RuntimeException ignored) {}
            }
            if (hudView != null) {
                try { wm.removeView(hudView); } catch (RuntimeException ignored) {}
                hudView = null;
            }
            if (controls != null) {
                try { wm.removeView(controls); } catch (RuntimeException ignored) {}
                controls = null;
            }
            main.removeCallbacks(hudTick);
            main.removeCallbacks(poll);
            Pinger.stop();
            if (renderer != null) renderer.release();
            glView = null;
            renderer = null;
        });
    }

    private void applyVisibility() {
        main.post(() -> {
            if (glView == null || wm == null) return;
            params.alpha = (robloxInFront && !shadeOpen) ? 1f : 0f;
            try { wm.updateViewLayout(glView, params); } catch (RuntimeException ignored) {}
            FilterService s = FilterService.instance;
            if (s != null) s.setActive(robloxInFront);
            updateHudVisibility();
        });
    }

    private void addHud() {
        hudView = new TextView(this);
        hudView.setTextColor(Color.WHITE);
        hudView.setTypeface(Typeface.MONOSPACE);
        int pad = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 5,
                getResources().getDisplayMetrics());
        hudView.setPadding(pad * 2, pad, pad * 2, pad);
        hudParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        hudParams.x = pad * 3;
        hudParams.y = pad * 2;
        hudParams.alpha = 0f;
        hudLook = -1;
        applyHudLook();
        wm.addView(hudView, hudParams);
        hudLastTick = System.currentTimeMillis();
        hudLastFrames = GlRenderer.frames;
        main.removeCallbacks(hudTick);
        main.postDelayed(hudTick, 1000);
    }

    /** Small floating buttons (screenshot / clip). Only these spots take touches. */
    private void addControls() {
        if (!Prefs.floatBtns || (!Prefs.clip && !Prefs.shotBtn)) return;
        controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        if (Prefs.shotBtn) {
            controls.addView(makeButton("\uD83D\uDCF7", () -> {
                FilterService s = FilterService.instance;
                if (s != null) s.shotNow();
            }));
        }
        if (Prefs.clip) {
            controls.addView(makeButton("\uD83C\uDFAC", () -> {
                FilterService s = FilterService.instance;
                if (s != null) s.clipNow();
            }));
        }
        controlsParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        controlsParams.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        controlsParams.alpha = 0.6f;
        controls.setVisibility(android.view.View.GONE);
        wm.addView(controls, controlsParams);
    }

    private TextView makeButton(String label, Runnable action) {
        float d = getResources().getDisplayMetrics().density;
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        t.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(0xAA000000);
        t.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (46 * d), (int) (46 * d));
        lp.setMargins((int) (6 * d), (int) (6 * d), 0, 0);
        t.setLayoutParams(lp);
        t.setOnClickListener(v -> action.run());
        return t;
    }

    /** Position, text size and background from the settings; only touches the window if they changed. */
    private int hudLook = -1;

    private boolean applyHudLook() {
        int look = (Prefs.hudMinimal ? 100000 : 0) + Prefs.hudPos * 10000 + Prefs.hudSize * 1000 + Prefs.hudBg;
        if (look == hudLook) return false;
        hudLook = look;
        int pos = Prefs.hudPos;
        hudParams.gravity = (pos < 2 ? Gravity.TOP : Gravity.BOTTOM)
                | (pos % 2 == 0 ? Gravity.START : Gravity.END);
        // Minimal mode shows only the FPS, so it can be much bigger.
        hudView.setTextSize(TypedValue.COMPLEX_UNIT_SP,
                Prefs.HUD_SIZE_SP[Prefs.hudSize] * (Prefs.hudMinimal ? 1.8f : 1f));
        int a = Math.round(Prefs.hudBg / 100f * 255);
        hudView.setBackgroundColor(a << 24);
        return true;
    }

    private static boolean anyHudItem() {
        if (Prefs.hudMinimal) return true;
        for (boolean b : Prefs.hudItem) if (b) return true;
        return false;
    }

    private void updateHudVisibility() {
        if (controls != null) {
            controls.setVisibility((robloxInFront && !shadeOpen) ? android.view.View.VISIBLE : android.view.View.GONE);
        }
        // Ping runs whenever you're playing (not only with the overlay on) so the
        // after-game graph has it too.
        if (robloxInFront && !shadeOpen) Pinger.start(); else Pinger.stop();
        if (hudView == null) return;
        boolean show = robloxInFront && !shadeOpen && Prefs.hud && anyHudItem();
        hudParams.alpha = show ? 1f : 0f;
        try { wm.updateViewLayout(hudView, hudParams); } catch (RuntimeException ignored) {}
    }

    private void updateHud() {
        long now = System.currentTimeMillis();
        long dt = now - hudLastTick;
        hudLastTick = now;
        if (robloxInFront) playedMs += dt;
        int fr = GlRenderer.frames;
        if (dt > 0) hudFps = Math.round((fr - hudLastFrames) * 1000f / dt);
        hudLastFrames = fr;
        FrameTimer.setActive(robloxInFront && !shadeOpen);
        Saver.onFps(robloxInFront, hudFps);
        if (robloxInFront && !shadeOpen) {
            Sessions.sample(hudFps, Pinger.lastMs, Saver.batteryTempC);
            Sessions.noteBattery(Saver.drainPerHour(), Saver.isCharging());
            if (Prefs.heatPrint) HeatPrintFile.onSecond(this, Saver.batteryTempC, Saver.isCharging());
            if (Prefs.stutterCause && FrameTimer.on()) {
                if (playContext == null) playContext = new PlayContext(this);
                Sessions.noteCause(FrameTimer.hitchesNow(), playContext.now());
            }
        }
        if (!Prefs.stutterCause) playContext = null;

        boolean show = robloxInFront && !shadeOpen && Prefs.hud && anyHudItem();
        if (hudParams != null && (hudParams.alpha > 0f) != show) updateHudVisibility();
        if (!show) return;
        if (applyHudLook()) {
            try { wm.updateViewLayout(hudView, hudParams); } catch (RuntimeException ignored) {}
        }

        if (Prefs.hudMinimal) {
            hudView.setText(String.valueOf(hudFps));
            return;
        }
        int ping = Pinger.lastMs;
        long secs = playedMs / 1000;
        java.util.List<String> parts = new java.util.ArrayList<>();
        if (Prefs.hudItem[0]) parts.add("Ping " + (ping < 0 ? "--" : ping + "ms"));
        if (Prefs.hudItem[1]) parts.add("FPS " + hudFps);
        if (Prefs.hudItem[2]) parts.add(Saver.batteryPct < 0 ? "--%" : Saver.batteryPct + "%");
        if (Prefs.hudItem[3]) parts.add(String.format(java.util.Locale.US, "%.1f\u00B0C", Saver.batteryTempC));
        if (Prefs.hudItem[4]) parts.add(String.format(java.util.Locale.US, "%d:%02d:%02d",
                secs / 3600, (secs / 60) % 60, secs % 60));
        if (Prefs.hudItem[5]) {
            float perHour = Saver.drainPerHour();
            parts.add(Saver.isCharging() ? "Charging"
                    : perHour < 0 ? "--%/h" : String.format(java.util.Locale.US, "%.0f%%/h", perHour));
        }
        if (Prefs.hudItem[6]) {
            int low = FrameTimer.lowFpsNow();
            parts.add("1% low " + (low < 0 ? "--" : String.valueOf(low)));
        }
        if (Prefs.hudItem[7]) {
            parts.add(BatteryEstimate.overlay(Saver.isCharging(), Saver.batteryPct, Saver.drainPerHour()));
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) sb.append(i % 3 == 0 ? "\n" : "  "); // three per line
            sb.append(parts.get(i));
        }
        if (Prefs.saver && !Saver.reason.isEmpty()) sb.append("\nSaver: ").append(Saver.reason);
        hudView.setText(sb.toString());
    }
}
