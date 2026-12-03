package com.glimmer.filter;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.PowerManager;

/** Watches heat and battery, and tells the renderer how much to tone down the costly effects. */
final class Saver {
    static volatile float glowScale = 1f;
    static volatile float sharpScale = 1f;
    static volatile String reason = "";
    static volatile int batteryPct = -1;
    static volatile float batteryTempC = 0f;

    private static boolean charging = false;
    private static int thermal = 0;
    private static int smartLevel = 0;
    private static float baseline = 0f;
    private static int lowSecs = 0, goodSecs = 0;
    private static PowerManager.OnThermalStatusChangedListener thermalListener;
    private static BroadcastReceiver receiver;

    static synchronized void start(Context c) {
        stop(c);
        smartLevel = 0; baseline = 0f; lowSecs = 0; goodSecs = 0;
        Context app = c.getApplicationContext();
        receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context ctx, Intent i) { readBattery(i); recompute(); }
        };
        Intent sticky = app.registerReceiver(receiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (sticky != null) readBattery(sticky);

        PowerManager pm = app.getSystemService(PowerManager.class);
        thermal = pm.getCurrentThermalStatus();
        thermalListener = status -> { thermal = status; recompute(); };
        pm.addThermalStatusListener(app.getMainExecutor(), thermalListener);
        recompute();
    }

    static synchronized void stop(Context c) {
        Context app = c.getApplicationContext();
        if (receiver != null) {
            try { app.unregisterReceiver(receiver); } catch (RuntimeException ignored) {}
            receiver = null;
        }
        if (thermalListener != null) {
            app.getSystemService(PowerManager.class).removeThermalStatusListener(thermalListener);
            thermalListener = null;
        }
        glowScale = 1f;
        sharpScale = 1f;
        reason = "";
    }

    /** Called once a second while the filter runs. Lowers effects when FPS falls well below normal. */
    static synchronized void onFps(boolean active, int fps) {
        // Glimmer only counts frames that change, so a still screen (menu, loading) reads as very
        // low FPS without being lag. Ignore those seconds instead of lowering effects.
        if (!Prefs.smart || !active || fps < 15) { lowSecs = 0; goodSecs = 0; return; }
        baseline = Math.max(fps, baseline * 0.995f);
        if (fps < baseline * 0.7f && fps < 55) { lowSecs++; goodSecs = 0; }
        else if (fps >= baseline * 0.9f) { goodSecs++; lowSecs = 0; }
        else { lowSecs = 0; goodSecs = 0; }
        if (lowSecs >= 4 && smartLevel < 3) {
            smartLevel++; lowSecs = 0; baseline = fps; recompute();
        } else if (goodSecs >= 30 && smartLevel > 0) {
            smartLevel--; goodSecs = 0; recompute();
        }
    }

    private static void readBattery(Intent i) {
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        batteryPct = level < 0 ? -1 : Math.round(level * 100f / scale);
        batteryTempC = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
        int plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        charging = plugged != 0;
    }

    private static synchronized void recompute() {
        float g = 1f, s = 1f;
        String why = "";
        int heat = thermal;
        if (batteryTempC >= 44f) heat = Math.max(heat, PowerManager.THERMAL_STATUS_SEVERE);
        else if (batteryTempC >= 41f) heat = Math.max(heat, PowerManager.THERMAL_STATUS_MODERATE);

        if (heat >= PowerManager.THERMAL_STATUS_SEVERE) {
            g = 0f; s = 0f; why = "very hot: glow and sharpen paused";
        } else if (heat == PowerManager.THERMAL_STATUS_MODERATE) {
            g = 0f; s = 0.5f; why = "hot: glow off, sharpen halved";
        }
        if (!charging && batteryPct >= 0) {
            if (batteryPct <= 10) { g = 0f; s = 0f; why = "battery very low: glow and sharpen off"; }
            else if (batteryPct <= 20 && g > 0f) { g = 0f; why = "battery low: glow off"; }
        }
        if (Prefs.smart && smartLevel > 0) {
            g = 0f;
            if (smartLevel == 2) s = Math.min(s, 0.5f);
            if (smartLevel >= 3) s = 0f;
            if (why.isEmpty()) why = "low FPS: effects reduced (level " + smartLevel + ")";
        }
        glowScale = g;
        sharpScale = s;
        reason = why;
    }

    private Saver() {}
}
