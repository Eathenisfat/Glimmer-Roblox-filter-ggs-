package com.glimmer.filter;

import java.util.Arrays;

/**
 * Frame-time statistics: 1% low FPS, hitches, pacing (jitter) and the slowest frame of every second.
 * No Android code. Memory is bounded: frame times go into a fixed histogram (0.1 ms steps up to 2 s)
 * and the per-second series stops growing after {@link #MAX_SECONDS}. Adding a frame never allocates
 * (the series array only grows a few times per session).
 */
final class FrameStats {
    /** A counted frame that took longer than this is a hitch. */
    static final float HITCH_MS = 50f;
    /** A gap longer than this is a pause (still screen, app in background), not a slow frame: ignored. */
    static final float PAUSE_MS = 2000f;
    /**
     * Still screens: Roblox may only draw a frame now and then. A frame longer than {@link #IDLE_MIN_MS} is
     * counted (as a hitch) only while the game is clearly drawing: the running average of counted frames is
     * under {@link #ACTIVE_AVG_MS} (about 30 FPS or better) and the frame is at most {@link #FREEZE_MAX_MS}.
     * Otherwise (no average yet, a slower average, or a longer gap) it is an idle pause, left out of everything.
     * Frames up to {@link #IDLE_MIN_MS} are always counted, so a steady slow game (say 15 FPS) still gets numbers.
     */
    static final float IDLE_MIN_MS = 250f, ACTIVE_AVG_MS = 33f, FREEZE_MAX_MS = 1000f;
    /** Weight of a new frame in the running average (exponential moving average). */
    private static final float AVG_WEIGHT = 1f / 16f;
    /** Pacing words use these limits on jitter (std dev / mean of the frame time). */
    static final float JITTER_SMOOTH = 0.20f, JITTER_UNEVEN = 0.45f;
    /** Stop recording after 4 hours, like the Sessions graphs. */
    static final int MAX_SECONDS = 4 * 3600;
    /** Need this many frames before the numbers mean anything. */
    static final int MIN_FRAMES = 30;

    private static final float STEP_MS = 0.1f;
    private static final int BUCKETS = (int) (PAUSE_MS / STEP_MS) + 1;
    private static final long NS_PER_MS = 1_000_000L;

    private int[] hist;
    private long count, hitches;
    private double sum, sumSq;
    private long lastNs = -1;
    private float avgMs = -1f;   // running average of counted frames; -1 = unknown (start, after a gap)
    private double secMs;
    private float worstInSec;
    private float[] series = new float[64];
    private int seriesLen;

    void reset() {
        if (hist != null) Arrays.fill(hist, 0);
        count = 0; hitches = 0; sum = 0; sumSq = 0;
        lastNs = -1; secMs = 0; worstInSec = 0; seriesLen = 0; avgMs = -1f;
    }

    /** Forget the previous timestamp (capture was inactive, or recording was off for a while). */
    void gap() {
        lastNs = -1;
        avgMs = -1f;
    }

    /** True once the 4 hour limit is reached. */
    boolean full() {
        return seriesLen >= MAX_SECONDS;
    }

    /**
     * Add one frame by its timestamp in nanoseconds (SurfaceTexture timestamps).
     * The first frame, a timestamp that did not move forward and gaps over 2 s are not counted.
     */
    void addTimestamp(long ns) {
        if (lastNs < 0 || ns < lastNs) {   // first frame, or the clock went backwards: start over from here
            lastNs = ns;
            return;
        }
        long dt = ns - lastNs;
        lastNs = ns;
        if (dt == 0) return;               // the same frame twice
        addFrameTime(dt / (float) NS_PER_MS);
    }

    /**
     * Add one frame time in milliseconds. NaN, zero, negative and pause-sized values are ignored, and so is an
     * idle pause on a still screen (see {@link #IDLE_MIN_MS}). Every other frame is counted.
     */
    void addFrameTime(float ms) {
        if (!(ms > 0f) || full()) return;                    // !(x > 0) also catches NaN
        if (ms > PAUSE_MS) return;
        if (ms > IDLE_MIN_MS && (avgMs < 0f || avgMs >= ACTIVE_AVG_MS || ms > FREEZE_MAX_MS)) {
            return;                         // idle pause on a still screen: not a hitch, not in the average
        }
        avgMs = avgMs < 0f ? ms : avgMs + (ms - avgMs) * AVG_WEIGHT;
        if (ms > HITCH_MS) hitches++;
        if (hist == null) hist = new int[BUCKETS];
        int b = Math.min(BUCKETS - 1, (int) (ms / STEP_MS));
        hist[b]++;
        count++;
        sum += ms;
        sumSq += (double) ms * ms;
        if (ms > worstInSec) worstInSec = ms;
        secMs += ms;
        if (secMs >= 1000.0) {
            push(worstInSec);
            secMs -= 1000.0;
            if (secMs > 1000.0) secMs = 0;
            worstInSec = 0;
        }
    }

    private void push(float v) {
        if (seriesLen >= MAX_SECONDS) return;
        if (seriesLen == series.length) series = Arrays.copyOf(series, Math.min(MAX_SECONDS, series.length * 2));
        series[seriesLen++] = v;
    }

    long frames() { return count; }

    long hitches() { return hitches; }

    /** True when there is enough data to show the numbers. */
    boolean hasData() { return count >= MIN_FRAMES; }

    /** Average FPS over the recorded frames, or -1 without data. */
    float avgFps() {
        return count == 0 || sum <= 0 ? -1f : (float) (count * 1000.0 / sum);
    }

    /**
     * 1% low FPS: the FPS of the slowest 1% of frames (the 99th percentile frame time).
     * With fewer than 100 frames this is the single slowest frame. -1 without data.
     */
    float lowFps() {
        if (count == 0 || hist == null) return -1f;
        long rank = Math.max(1, (count + 99) / 100);   // how many of the slowest frames make up 1%
        long seen = 0;
        for (int b = BUCKETS - 1; b >= 0; b--) {
            seen += hist[b];
            if (seen >= rank) {
                float ms = (b + 0.5f) * STEP_MS;       // middle of the bucket
                return ms <= 0f ? -1f : 1000f / ms;
            }
        }
        return -1f;
    }

    /** Jitter = standard deviation of the frame time divided by its mean. -1 without data. */
    float jitter() {
        if (count < 2 || sum <= 0) return -1f;
        double mean = sum / count;
        double var = sumSq / count - mean * mean;
        if (var < 0) var = 0;
        return (float) (Math.sqrt(var) / mean);
    }

    /** 0 = Smooth, 1 = Slightly uneven, 2 = Uneven, -1 = unknown. */
    static int pacingLevel(float jitter) {
        if (!(jitter >= 0f)) return -1;      // NaN or negative
        if (jitter < JITTER_SMOOTH) return 0;
        if (jitter <= JITTER_UNEVEN) return 1;
        return 2;
    }

    static String pacingWord(int level) {
        switch (level) {
            case 0: return "Smooth";
            case 1: return "Slightly uneven";
            case 2: return "Uneven";
            default: return "unknown";
        }
    }

    /** Slowest frame (ms) of each full second so far, plus the unfinished last second if it is over half done. */
    float[] worstPerSecond() {
        int n = seriesLen + (secMs >= 500.0 && worstInSec > 0 ? 1 : 0);
        float[] out = Arrays.copyOf(series, n);
        if (n > seriesLen) out[n - 1] = worstInSec;
        return out;
    }

    /**
     * Shrinks a series to at most {@code points} values, keeping the WORST value of each bucket
     * (a spike must stay visible). Empty or null gives an empty array.
     */
    static float[] shrinkMax(float[] in, int points) {
        if (in == null || in.length == 0 || points <= 0) return new float[0];
        int m = Math.min(in.length, points);
        float[] out = new float[m];
        for (int b = 0; b < m; b++) {
            int from = (int) ((long) b * in.length / m), to = (int) ((long) (b + 1) * in.length / m);
            float mx = 0;
            for (int i = from; i < to; i++) if (in[i] > mx) mx = in[i];
            out[b] = mx;
        }
        return out;
    }
}
