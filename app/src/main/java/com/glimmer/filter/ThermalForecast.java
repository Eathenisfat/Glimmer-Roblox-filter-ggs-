package com.glimmer.filter;

/**
 * Turns PowerManager.getThermalHeadroom(forecast) readings into a trim level for the heavy-effects guard.
 * Headroom is 0..1+ where 1.0 means the phone starts throttling; NaN means "this phone can't tell".
 * No Android code. Hysteresis: it trips at one limit and only releases well below it.
 */
final class ThermalForecast {
    /** How far ahead we ask Android to look, in seconds (the API allows 0..60). */
    static final int FORECAST_SECS = 30;
    /** How often the Saver asks, in seconds. */
    static final int POLL_SECS = 10;
    /** Level 1 from this headroom, level 2 (throttling) from 1.0. */
    static final float TRIP = 0.85f, THROTTLE = 1.0f;
    /** Back to level 0 only below this. */
    static final float RELEASE = 0.70f;

    private int level;

    int level() { return level; }

    void reset() { level = 0; }

    static boolean supported(float headroom) {
        return !Float.isNaN(headroom) && !Float.isInfinite(headroom) && headroom >= 0f;
    }

    /** Feed one reading; returns the trim level 0 (none), 1 (heat rising) or 2 (about to throttle). */
    int update(float headroom) {
        if (!supported(headroom)) { level = 0; return 0; }
        if (headroom >= THROTTLE) level = 2;
        else if (headroom >= TRIP) level = 1;
        else if (headroom < RELEASE) level = 0;
        else if (level == 2) level = 1;   // between release and trip: step down from throttling, keep trimming
        return level;
    }
}
