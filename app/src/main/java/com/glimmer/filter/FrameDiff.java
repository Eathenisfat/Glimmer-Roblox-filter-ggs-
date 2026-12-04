package com.glimmer.filter;

/** Tells how much a scene changed, from two tiny brightness grids. No Android code. */
final class FrameDiff {
    /** Grid used for comparing: small, so it's cheap and ignores tiny details and noise. */
    static final int GRID_W = 16, GRID_H = 9;

    /** Brightness (0..255) of one ARGB pixel. */
    static int luma(int argb) {
        int r = (argb >> 16) & 0xFF, g = (argb >> 8) & 0xFF, b = argb & 0xFF;
        return (r * 299 + g * 587 + b * 114) / 1000;
    }

    /** Average absolute difference in brightness (0..255) between two grids of the same size. */
    static float score(int[] a, int[] b) {
        if (a == null || b == null || a.length != b.length || a.length == 0) return 255f;
        long sum = 0;
        for (int i = 0; i < a.length; i++) sum += Math.abs(a[i] - b[i]);
        return sum / (float) a.length;
    }

    /** Scores below this are treated as "the scene didn't change" by default. */
    static final float DEFAULT_THRESHOLD = 6f;

    private FrameDiff() {}
}
