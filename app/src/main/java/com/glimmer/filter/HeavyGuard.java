package com.glimmer.filter;

/**
 * Decides when the heavy effects (Lift dark areas, Smooth jagged edges, Visibility boost, ground gloss,
 * color fringe) must be switched off, and when they may come back. No Android code.
 *
 * Off when: FPS stays low for several seconds, the heat saver trips, or the thermal forecast says
 * "trim" (feature 9 feeds {@link #setTrim}; it is 0 until then). Back on only after a minimum time
 * with no problem; every quick re-trip waits longer, so it never flaps.
 */
final class HeavyGuard {
    static final String R_LOW_FPS = "heavy effects off (low FPS)";
    static final String R_RISING = "heavy effects off (heat rising)";
    static final String R_HOT = "heavy effects off (phone hot)";
    static final String R_SAVER = "heavy effects off (saver)";
    static final String R_BACK = "heavy effects back on";

    /** What the heat saver says. */
    static final int CAUSE_NONE = 0, CAUSE_HEAT = 1, CAUSE_OTHER = 2;

    /** Low FPS = below this, but not so low that it just means a still screen. */
    static final int LOW_FPS = 24, STILL_FPS = 10;
    static final int LOW_SECS_TO_TRIP = 6;
    static final int HOLD_HEAT_SECS = 20, HOLD_FPS_SECS = 30, HOLD_MAX_SECS = 240;
    /** Seconds with no problem before heavy effects return. */
    static final int CLEAR_SECS = 10;
    static final int BACK_SHOW_SECS = 5;
    private static final int REPEAT_WINDOW_SECS = 120;

    private boolean on = true;
    private boolean wanted;
    private int saverCause, trim;
    private int lowSecs, offSecs, clearSecs, holdSecs, backSecs, backoff;
    private long now, lastRecovered = -1000000L;
    /** Why the effects went off: 0 none, 1 low FPS, 2 other (silent), 3 phone hot, 4 heat rising. */
    private int latched;

    boolean heavyOn() { return on; }

    void reset() {
        on = true; wanted = false; saverCause = 0; trim = 0;
        lowSecs = 0; offSecs = 0; clearSecs = 0; holdSecs = 0; backSecs = 0; backoff = 0;
        lastRecovered = now - 1000000L;
        latched = 0;
    }

    /** What the heat saver currently says (CAUSE_*). Trips at once. */
    void setSaverCause(int cause) {
        saverCause = cause;
        evaluateSignals();
    }

    /** Thermal forecast trim level: 0 = none (always, until heat prediction exists). */
    void setTrim(int level) {
        trim = Math.max(0, level);
        evaluateSignals();
    }

    private void evaluateSignals() {
        if (on && wanted && (saverCause != CAUSE_NONE || trim > 0)) trip(0);
    }

    private void trip(int lowFpsCause) {
        on = false;
        offSecs = 0; clearSecs = 0; backSecs = 0; lowSecs = 0;
        latched = lowFpsCause == 1 ? 1 : saverCause == CAUSE_HEAT ? 3 : trim > 0 ? 4 : 2;
        if (lowFpsCause == 1) {
            backoff = now - lastRecovered <= REPEAT_WINDOW_SECS ? Math.min(backoff + 1, 4) : 0;
            holdSecs = Math.min(HOLD_FPS_SECS << backoff, HOLD_MAX_SECS);
        } else {
            holdSecs = HOLD_HEAT_SECS;
        }
    }

    private boolean signal() {
        return saverCause != CAUSE_NONE || trim > 0;
    }

    /**
     * Call once a second.
     * @param active the game is in front
     * @param wanted at least one heavy effect is switched on by the user
     * @return true if heavy on/off or the reason text changed
     */
    boolean onSecond(boolean active, boolean wanted, int fps) {
        now++;
        String before = reason();
        boolean was = on;
        this.wanted = wanted;
        if (!wanted) {
            boolean changed = !on || backSecs > 0;
            int keepCause = saverCause, keepTrim = trim;
            reset();
            saverCause = keepCause; trim = keepTrim;
            return changed;
        }
        if (active && fps >= STILL_FPS && fps < LOW_FPS) lowSecs++; else lowSecs = 0;
        if (on) {
            if (signal()) trip(0);
            else if (lowSecs >= LOW_SECS_TO_TRIP) trip(1);
        } else {
            offSecs++;
            if (signal()) clearSecs = 0; else clearSecs++;
            if (offSecs >= holdSecs && clearSecs >= CLEAR_SECS) {
                on = true; backSecs = BACK_SHOW_SECS; lowSecs = 0; lastRecovered = now; latched = 0;
            }
        }
        if (on && backSecs > 0 && was) backSecs--;
        return was != on || !before.equals(reason());
    }

    /** Short text for "Saver: ..." (empty when there is nothing to say). */
    String reason() {
        if (!on) {
            if (saverCause == CAUSE_HEAT) return R_HOT;
            if (trim > 0) return R_RISING;
            if (saverCause == CAUSE_OTHER) return R_SAVER;
            if (latched == 1) return R_LOW_FPS;
            if (latched == 3) return R_HOT;
            if (latched == 4) return R_RISING;
            return R_SAVER;   // battery low / smart saver
        }
        return backSecs > 0 ? R_BACK : "";
    }
}
