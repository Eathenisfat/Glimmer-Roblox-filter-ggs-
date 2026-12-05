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
    /** False while the heavy effects (lift dark areas, smooth edges, visibility boost, gloss, fringe) must stay off. */
    static volatile boolean heavyOn = true;
    static volatile int batteryPct = -1;
    static volatile float batteryTempC = 0f;

    private static boolean charging = false;
    private static int thermal = 0;
    private static final SmartLevel smart = new SmartLevel();
    private static final DrainTracker drain = new DrainTracker();
    private static final HeavyGuard guard = new HeavyGuard();
    private static final ThermalForecast forecast = new ThermalForecast();
    private static PowerManager power;
    private static int forecastTick;
    /** Trim level from heat prediction right now (0 = none), for the bug report. */
    static volatile int trimLevel = 0;
    /** The phone is hot (moderate thermal status or battery at 41 C or more) or heat prediction is trimming. */
    static volatile boolean hot = false;
    private static PowerManager.OnThermalStatusChangedListener thermalListener;
    private static BroadcastReceiver receiver;

    static synchronized void start(Context c) {
        stop(c);
        smart.reset();
        drain.reset();
        guard.reset();
        forecast.reset();
        trimLevel = 0;
        forecastTick = 0;
        Context app = c.getApplicationContext();
        receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context ctx, Intent i) { readBattery(i); recompute(); }
        };
        Intent sticky = app.registerReceiver(receiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (sticky != null) readBattery(sticky);

        PowerManager pm = app.getSystemService(PowerManager.class);
        power = pm;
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
        guard.reset();
        forecast.reset();
        trimLevel = 0;
        power = null;
        heavyOn = true;
        glowScale = 1f;
        sharpScale = 1f;
        reason = "";
        hot = false;
    }

    /** Thermal forecast trim level from heat prediction (0 = none). */
    static synchronized void setTrim(int level) {
        guard.setTrim(level);
        recompute();
    }

    /**
     * Called once a second while the filter runs. Lowers effects when FPS falls well below normal
     * and the phone is warm (a slow game on a cool phone is not a heat problem).
     */
    static synchronized void onFps(boolean active, int fps) {
        // Battery drain is only measured while you're playing.
        if (active) drain.sample(System.currentTimeMillis(), batteryPct, charging); else drain.reset();
        if (!Prefs.smart) smart.clearCounters();
        else if (smart.onSecond(active, fps, SmartLevel.isWarm(batteryTempC, thermal))) recompute();
        updateForecast();
        if (Prefs.saver) guard.onSecond(active, Prefs.anyHeavy(), fps); else guard.reset();
        recompute();
    }

    /** Heat prediction: ask Android about every 10 s how close the phone is to throttling. */
    private static void updateForecast() {
        if (!Prefs.heatPredict || !Prefs.saver || power == null) {
            if (trimLevel != 0) { forecast.reset(); trimLevel = 0; guard.setTrim(0); }
            forecastTick = 0;
            return;
        }
        if (forecastTick++ % ThermalForecast.POLL_SECS != 0) return;
        int level = forecast.update(headroom(power));
        if (level != trimLevel) { trimLevel = level; guard.setTrim(level); }
    }

    /** getThermalHeadroom for the next 30 s, or NaN when this phone can't say (or on any error). */
    static float headroom(PowerManager pm) {
        try {
            return pm.getThermalHeadroom(ThermalForecast.FORECAST_SECS);
        } catch (RuntimeException e) {
            return Float.NaN;
        }
    }

    /** True if this phone reports thermal headroom (used by the settings screen). */
    static boolean headroomSupported(Context c) {
        PowerManager pm = c.getApplicationContext().getSystemService(PowerManager.class);
        return pm != null && ThermalForecast.supported(headroom(pm));
    }

    /** Battery percent used per hour while playing, or -1 until there is enough data. */
    static synchronized float drainPerHour() {
        return drain.perHour();
    }

    static boolean isCharging() {
        return charging;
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
        if (Prefs.smart && smart.level > 0) {
            g = 0f;
            if (smart.level == 2) s = Math.min(s, 0.5f);
            if (smart.level >= 3) s = 0f;
            if (why.isEmpty()) why = "warm and low FPS: effects reduced (level " + smart.level + ")";
        }
        int cause = !Prefs.saver ? HeavyGuard.CAUSE_NONE
                : heat >= PowerManager.THERMAL_STATUS_MODERATE ? HeavyGuard.CAUSE_HEAT
                : g == 0f ? HeavyGuard.CAUSE_OTHER : HeavyGuard.CAUSE_NONE;
        hot = heat >= PowerManager.THERMAL_STATUS_MODERATE || trimLevel >= 1;
        guard.setSaverCause(cause);
        heavyOn = guard.heavyOn();
        String gr = guard.reason();
        if (!gr.isEmpty()) why = why.isEmpty() ? gr : why + "; " + gr;
        glowScale = g;
        sharpScale = s;
        reason = why;
    }

    private Saver() {}
}
