package com.glimmer.filter;

/**
 * The smart saver's decision logic, with no Android code so it can be unit tested.
 * It only lowers effects when the FPS is low AND the phone is warm. A slow game on a cool
 * phone is usually the network or Roblox itself, so cutting effects would not help.
 */
final class SmartLevel {
    static final int MAX = 3;
    /** Battery temperature (deg C) from which the phone counts as warm. */
    static final float WARM_C = 38f;
    /** Android's THERMAL_STATUS_LIGHT. */
    static final int THERMAL_LIGHT = 1;

    int level;
    private float baseline;
    private int lowSecs, goodSecs, coolSecs;

    static boolean isWarm(float batteryTempC, int thermalStatus) {
        return batteryTempC >= WARM_C || thermalStatus >= THERMAL_LIGHT;
    }

    void reset() {
        level = 0; baseline = 0f; lowSecs = 0; goodSecs = 0; coolSecs = 0;
    }

    /** Forget the running counts (the setting is off) but keep the level. */
    void clearCounters() {
        lowSecs = 0; goodSecs = 0; coolSecs = 0;
    }

    /**
     * Call once a second while the filter runs.
     * @return true if the level changed
     */
    boolean onSecond(boolean active, int fps, boolean warm) {
        // Glimmer only counts frames that change, so a still screen (menu, loading) reads as very
        // low FPS without being lag. Ignore those seconds.
        if (!active || fps < 15) { lowSecs = 0; goodSecs = 0; return false; }
        baseline = Math.max(fps, baseline * 0.995f);

        if (!warm) {
            // Cool phone: never lower effects. Step back up after half a minute of staying cool.
            lowSecs = 0; goodSecs = 0;
            if (level > 0 && ++coolSecs >= 30) { level--; coolSecs = 0; return true; }
            return false;
        }
        coolSecs = 0;

        if (fps < baseline * 0.7f && fps < 55) { lowSecs++; goodSecs = 0; }
        else if (fps >= baseline * 0.9f) { goodSecs++; lowSecs = 0; }
        else { lowSecs = 0; goodSecs = 0; }
        if (lowSecs >= 4 && level < MAX) {
            level++; lowSecs = 0; baseline = fps;
            return true;
        } else if (goodSecs >= 30 && level > 0) {
            level--; goodSecs = 0;
            return true;
        }
        return false;
    }
}
