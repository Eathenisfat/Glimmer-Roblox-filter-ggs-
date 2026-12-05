package com.glimmer.filter;

/**
 * A coarse brightness map of the screen (32 x 18) that is smoothed over time, so the
 * "Lift dark areas" effect never flickers. Uploaded as a tiny texture. No Android code.
 */
final class LocalMap {
    static final int W = SceneStats.W, H = SceneStats.H, COUNT = W * H;
    /** Time constant of the smoothing, seconds. */
    static final float SMOOTH_SECS = 0.7f;

    private final float[] map = new float[COUNT];
    private boolean primed;

    LocalMap() { reset(); }

    void reset() {
        java.util.Arrays.fill(map, 0.5f);
        primed = false;
    }

    /** @param luma COUNT brightness values 0..1, row 0 = bottom of the screen */
    void update(float[] luma, float dt) {
        if (luma == null || luma.length < COUNT || Float.isNaN(dt) || dt <= 0f) return;
        if (!primed) {
            for (int i = 0; i < COUNT; i++) map[i] = clean(luma[i]);
            primed = true;
            return;
        }
        float a = 1f - (float) Math.exp(-Math.min(dt, 0.5f) / SMOOTH_SECS);
        for (int i = 0; i < COUNT; i++) map[i] += (clean(luma[i]) - map[i]) * a;
    }

    float get(int i) { return map[i]; }

    /**
     * The map as bytes (0..255), ready for a luminance texture. Each cell takes the DARKEST of its 3 x 3
     * neighbours, so a dark patch keeps its own edge dark: the blurry map would otherwise lift the rim of a
     * dark shape less than its middle (a bevel look) when it sits next to something bright.
     */
    void toBytes(byte[] out) {
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                float m = 1f;
                for (int dy = -1; dy <= 1; dy++) {
                    int yy = Math.max(0, Math.min(H - 1, y + dy));
                    for (int dx = -1; dx <= 1; dx++) {
                        int xx = Math.max(0, Math.min(W - 1, x + dx));
                        m = Math.min(m, map[yy * W + xx]);
                    }
                }
                out[y * W + x] = (byte) Math.round(m * 255f);
            }
        }
    }

    private static float clean(float v) {
        return Float.isNaN(v) ? 0.5f : Math.max(0f, Math.min(1f, v));
    }
}
