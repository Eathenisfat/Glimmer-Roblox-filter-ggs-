package com.glimmer.filter;

/**
 * Glue between the GL thread (frame timestamps) and the rest of the app. One shared {@link FrameStats}
 * for the current session. Does nothing (no work, no memory) unless "Record stutter details" is on
 * (the "1% low FPS" overlay item needs it) and Roblox is in front.
 */
final class FrameTimer {
    private static final FrameStats stats = new FrameStats();
    private static volatile boolean active;
    private static volatile boolean running;

    /** Called by the overlay once a second: true while Roblox is in front and the shade is closed. */
    static void setActive(boolean a) {
        active = a;
    }

    /** True when frames should be timed right now. Cheap: two volatile reads. */
    static boolean on() {
        return active && Prefs.recordStutter();
    }

    /** GL thread, only when {@link #on()}. */
    static synchronized void frame(long timestampNs) {
        running = true;
        stats.addTimestamp(timestampNs);
    }

    /** GL thread, when not on(): forgets the last timestamp so a pause never counts as a slow frame. */
    static void idle() {
        if (!running) return;
        synchronized (FrameTimer.class) {
            stats.gap();
            running = false;
        }
    }

    static synchronized void reset() {
        stats.reset();
        running = false;
    }

    /** Live 1% low FPS for the overlay, or -1 until there is data. */
    static synchronized int lowFpsNow() {
        return stats.hasData() ? Math.round(stats.lowFps()) : -1;
    }

    /** Hitches counted so far in this session (for the stutter cause guess). */
    static synchronized long hitchesNow() {
        return stats.hitches();
    }

    /** Copy of the numbers for the finished session, or null when too little was recorded. */
    static synchronized Snapshot snapshot() {
        if (!stats.hasData()) return null;
        Snapshot s = new Snapshot();
        s.lowFps = stats.lowFps();
        s.hitches = (int) Math.min(Integer.MAX_VALUE, stats.hitches());
        s.jitter = stats.jitter();
        s.worstMs = stats.worstPerSecond();
        return s;
    }

    static final class Snapshot {
        float lowFps, jitter;
        int hitches;
        float[] worstMs;
    }

    private FrameTimer() {}
}
