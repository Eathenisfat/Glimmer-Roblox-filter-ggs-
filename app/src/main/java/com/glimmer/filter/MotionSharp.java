package com.glimmer.filter;

/**
 * "Sharpen less while moving": compares two probe pictures (brightness only) and gives a scale for
 * the Sharpen value. 1 = full sharpening (still picture), down to 0.3 at full strength while moving.
 * A whole-screen brightness change (flash, fade) is not counted as motion. The scale drops quickly
 * when motion starts and comes back slowly, so it does not flicker. No Android code.
 */
final class MotionSharp {
    /** Mean change (0..1 brightness) at or below which the picture counts as still. */
    static final float STILL = 0.008f;
    /** Mean change at or above which the picture counts as fully moving. */
    static final float MOVING = 0.05f;
    /** Largest share of sharpening removed at strength 1. */
    static final float MAX_CUT = 0.7f;
    static final float TAU_DOWN = 0.15f, TAU_UP = 0.6f;
    static final float DT_MIN = 0.01f, DT_MAX = 0.5f;

    private float[] prev;
    private float scale = 1f;

    /**
     * @param luma   brightness of each probe cell, 0..1
     * @param dt     seconds since the last call
     * @param amount strength 0..1
     * @return the new scale
     */
    float update(float[] luma, float dt, float amount) {
        if (luma == null) return scale;
        float target = 1f;
        if (prev != null && prev.length == luma.length && luma.length > 0) {
            float m = motion(prev, luma);
            float t = ramp(m);
            float a = Math.max(0f, Math.min(1f, amount));
            target = 1f - a * MAX_CUT * t;
        }
        if (prev == null || prev.length != luma.length) prev = new float[luma.length];
        System.arraycopy(luma, 0, prev, 0, luma.length);

        float d = Math.max(DT_MIN, Math.min(DT_MAX, dt));
        float tau = target < scale ? TAU_DOWN : TAU_UP;
        scale += (target - scale) * (1f - (float) Math.exp(-d / tau));
        if (scale > 1f) scale = 1f;
        if (scale < 1f - MAX_CUT) scale = 1f - MAX_CUT;
        return scale;
    }

    float scale() {
        return scale;
    }

    void reset() {
        prev = null;
        scale = 1f;
    }

    /** Mean absolute change per cell after removing the average (global) change. */
    static float motion(float[] p, float[] l) {
        int n = Math.min(p.length, l.length);
        if (n == 0) return 0f;
        double meanD = 0;
        for (int i = 0; i < n; i++) meanD += l[i] - p[i];
        meanD /= n;
        double m = 0;
        for (int i = 0; i < n; i++) m += Math.abs(l[i] - p[i] - meanD);
        return (float) (m / n);
    }

    /** 0 at STILL or below, 1 at MOVING or above, linear between. */
    static float ramp(float m) {
        if (m <= STILL) return 0f;
        if (m >= MOVING) return 1f;
        return (m - STILL) / (MOVING - STILL);
    }
}
