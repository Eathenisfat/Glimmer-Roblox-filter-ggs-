package com.glimmer.filter;

import java.util.Arrays;

/**
 * What the scene probe measured: average brightness, color saturation and contrast, all 0..1.
 * Built from the tiny RGBA picture the probe reads back (a few KB). No Android code.
 */
final class SceneStats {
    /** Probe size (cells). */
    static final int W = 32, H = 18, COUNT = W * H;

    final float brightness;
    final float saturation;
    final float contrast;

    SceneStats(float brightness, float saturation, float contrast) {
        this.brightness = brightness;
        this.saturation = saturation;
        this.contrast = contrast;
    }

    /** A mid-grey scene: what we assume when nothing could be measured. */
    static SceneStats neutral() {
        return new SceneStats(0.45f, 0.4f, 0.2f);
    }

    /** Brightness of one pixel (0..255 each channel), 0..1. */
    static float luma(int r, int g, int b) {
        return (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f;
    }

    /**
     * Reads RGBA bytes (R,G,B,A per pixel). Writes each pixel's brightness into {@code lumaOut}
     * (may be null). Returns null if there is not enough data.
     */
    static SceneStats from(byte[] rgba, int pixels, float[] lumaOut) {
        if (rgba == null || pixels <= 0 || rgba.length < pixels * 4) return null;
        if (lumaOut != null && lumaOut.length < pixels) return null;
        float[] l = lumaOut != null ? lumaOut : new float[pixels];
        double sumL = 0, sumS = 0;
        for (int i = 0; i < pixels; i++) {
            int r = rgba[i * 4] & 0xFF, g = rgba[i * 4 + 1] & 0xFF, b = rgba[i * 4 + 2] & 0xFF;
            l[i] = luma(r, g, b);
            sumL += l[i];
            int mx = Math.max(r, Math.max(g, b)), mn = Math.min(r, Math.min(g, b));
            sumS += mx == 0 ? 0 : (mx - mn) / (float) mx;
        }
        // Contrast = spread between the dark and the bright parts (5th to 95th percentile),
        // so one tiny bright light does not count as "high contrast".
        float[] sorted = Arrays.copyOf(l, pixels);
        Arrays.sort(sorted);
        float lo = sorted[Math.min(pixels - 1, (int) (pixels * 0.05f))];
        float hi = sorted[Math.min(pixels - 1, (int) (pixels * 0.95f))];
        return new SceneStats(clamp01((float) (sumL / pixels)), clamp01((float) (sumS / pixels)),
                clamp01(hi - lo));
    }

    static float clamp01(float v) {
        return Float.isNaN(v) ? 0f : Math.max(0f, Math.min(1f, v));
    }
}
