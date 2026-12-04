package com.glimmer.filter;

/**
 * Works out battery drain in percent per hour from the battery percentage over time.
 * The percentage only moves in whole steps, so the rate is measured between steps
 * (starting from the first step we see) instead of from when play began.
 * No Android code here, so it can be unit tested.
 */
final class DrainTracker {
    /** Need at least this long between the first and latest step to trust the rate. */
    static final long MIN_MS = 60_000;

    private int lastPct = -1;
    private int anchorPct = -1;
    private long anchorMs;
    private long lastChangeMs;

    void reset() {
        lastPct = -1; anchorPct = -1; anchorMs = 0; lastChangeMs = 0;
    }

    /** Call about once a second. */
    void sample(long nowMs, int pct, boolean charging) {
        if (charging || pct < 0) { reset(); return; }
        if (lastPct < 0) { lastPct = pct; return; }
        if (pct > lastPct) { reset(); lastPct = pct; return; } // charged or recalibrated
        if (pct < lastPct) {
            if (anchorPct < 0) { anchorPct = pct; anchorMs = nowMs; }
            lastPct = pct;
            lastChangeMs = nowMs;
        }
    }

    /** Percent per hour, or -1 while there isn't enough data yet. */
    float perHour() {
        if (anchorPct < 0) return -1f;
        int drop = anchorPct - lastPct;
        long ms = lastChangeMs - anchorMs;
        if (drop < 1 || ms < MIN_MS) return -1f;
        return drop / (ms / 3_600_000f);
    }
}
