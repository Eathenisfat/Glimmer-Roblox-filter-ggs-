package com.glimmer.filter;

import java.util.Random;

/**
 * "Blind test: find my look". Six rounds of "which picture looks better?" between two unnamed looks.
 * Each round varies two of: sharpen, contrast, saturation, warmth, brightness. Every answer halves the
 * range of the values that were shown, and the result is the middle of what is left. A value that never got a
 * clear answer (only "Can't tell") keeps its starting value. Glow, vignette,
 * shadows and highlights are never changed. Works on slider values (0..100). No Android code.
 */
final class BlindTest {
    static final int ROUNDS = 6;
    static final int LEFT = 0, RIGHT = 1, SAME = 2;

    /** Slider indexes that are tested: sharpen, contrast, saturation, warmth, brightness. */
    static final int[] TESTED = {0, 1, 2, 3, 6};
    /** Safe bounds per slider index (only the TESTED ones matter). */
    static final int[] LO = {0, 25, 15, 15, 0, 0, 25, 0, 0};
    static final int[] HI = {90, 85, 95, 85, 100, 100, 75, 100, 100};
    /** The two values varied in each round. */
    static final int[][] PAIRS = {{6, 1}, {2, 3}, {0, 6}, {1, 2}, {3, 0}, {6, 2}};
    /** Start range is the current value +- this. */
    static final int START_HALF = 20;
    /** Narrowest range used for the two candidates, so they always look different. */
    static final float MIN_WIDTH = 12f;

    private final int[] base;
    private final float[] lo = new float[Presets.COUNT], hi = new float[Presets.COUNT];
    private final Random rnd;
    private int round;          // 0-based, ROUNDS = done
    private final int[] left = new int[Presets.COUNT], right = new int[Presets.COUNT];
    /** For each value in the current round: true if LEFT has the higher value. */
    private final boolean[] leftHigh = new boolean[Presets.COUNT];
    /** True once a round that varied this value got a clear Left/Right answer. */
    private final boolean[] decided = new boolean[Presets.COUNT];

    BlindTest(int[] current9, Random rnd) {
        base = new int[Presets.COUNT];
        for (int i = 0; i < Presets.COUNT; i++) base[i] = i < current9.length ? current9[i] : Presets.PRESETS[0][i];
        this.rnd = rnd;
        for (int i : TESTED) {
            float l = Math.max(LO[i], base[i] - START_HALF);
            float h = Math.min(HI[i], base[i] + START_HALF);
            if (l > h) {                      // the current value is outside the safe bounds
                l = h = base[i] < LO[i] ? LO[i] : HI[i];
            }
            lo[i] = l;
            hi[i] = h;
        }
        setUp();
    }

    int round() {
        return Math.min(round, ROUNDS - 1) + 1;
    }

    boolean done() {
        return round >= ROUNDS;
    }

    int[] left() {
        return left.clone();
    }

    int[] right() {
        return right.clone();
    }

    /** The slider indexes varied in the current round. */
    int[] varied() {
        return PAIRS[Math.min(round, ROUNDS - 1)].clone();
    }

    void pick(int choice) {
        if (done()) return;
        for (int i : PAIRS[round]) {
            widen(i);
            float w = hi[i] - lo[i], mid = (lo[i] + hi[i]) / 2f;
            if (choice == SAME) {
                lo[i] += w / 4f;
                hi[i] -= w / 4f;
            } else {
                decided[i] = true;
                boolean chosenHigh = (choice == LEFT) == leftHigh[i];
                if (chosenHigh) lo[i] = mid; else hi[i] = mid;
            }
        }
        round++;
        if (!done()) setUp();
    }

    /** The found look: middle of each range for values with a clear answer; everything else as it was. */
    int[] result() {
        int[] r = base.clone();
        for (int i : TESTED) if (decided[i]) r[i] = clampInt(i, Math.round((lo[i] + hi[i]) / 2f));
        return r;
    }

    private void setUp() {
        int[] pair = PAIRS[round];
        for (int i = 0; i < Presets.COUNT; i++) { left[i] = base[i]; right[i] = base[i]; }
        for (int i : TESTED) {
            // The middle once answered, otherwise the starting value (kept inside the safe bounds on screen).
            int v = clampInt(i, decided[i] ? Math.round((lo[i] + hi[i]) / 2f) : base[i]);
            left[i] = v;
            right[i] = v;
        }
        for (int i : pair) {
            widen(i);
            float w = hi[i] - lo[i];
            int a = clampInt(i, Math.round(lo[i] + w / 4f));
            int b = clampInt(i, Math.round(hi[i] - w / 4f));
            leftHigh[i] = rnd.nextBoolean();
            left[i] = leftHigh[i] ? b : a;
            right[i] = leftHigh[i] ? a : b;
        }
    }

    /** Ranges narrower than MIN_WIDTH are widened around their middle, kept inside the safe bounds. */
    private void widen(int i) {
        if (hi[i] - lo[i] >= MIN_WIDTH) return;
        float mid = (lo[i] + hi[i]) / 2f;
        float l = mid - MIN_WIDTH / 2f, h = mid + MIN_WIDTH / 2f;
        if (l < LO[i]) { h += LO[i] - l; l = LO[i]; }
        if (h > HI[i]) { l -= h - HI[i]; h = HI[i]; }
        lo[i] = Math.max(LO[i], l);
        hi[i] = Math.min(HI[i], h);
    }

    private static int clampInt(int i, int v) {
        return Math.max(LO[i], Math.min(HI[i], v));
    }
}
