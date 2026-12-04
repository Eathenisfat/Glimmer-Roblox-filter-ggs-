package com.glimmer.filter;

import java.util.List;

/**
 * Preset tables and small helpers with no Android code in them, so they can be unit tested
 * on a normal computer.
 */
final class Presets {
    static final String[] NAMES = {
            "Sharpen", "Contrast", "Saturation", "Warmth", "Glow", "Vignette", "Brightness",
            "Shadows", "Highlights"};
    static final int COUNT = NAMES.length;
    /** Index of the Brightness slider. */
    static final int BRIGHTNESS = 6;

    static final String[] PRESET_NAMES = {"Off", "Vivid", "Crisp", "Cinematic", "Warm"};
    static final int[][] PRESETS = {
            {0, 50, 50, 50, 0, 0, 50, 50, 50},
            {30, 58, 72, 55, 25, 0, 52, 50, 50},
            {75, 56, 58, 50, 0, 0, 50, 50, 50},
            {40, 64, 45, 45, 35, 45, 46, 50, 50},
            {20, 55, 60, 75, 20, 10, 52, 50, 50}};

    /** A preset read from a code. */
    static final class Decoded {
        final String name;
        final int[] values;
        Decoded(String name, int[] values) { this.name = name; this.values = values; }
    }

    /** Builds a code like "GLIMMER:Sunset:30,58,72,55,25,0,52,55,50". */
    static String encode(String name, int[] vals) {
        StringBuilder sb = new StringBuilder("GLIMMER:");
        sb.append(name.replace(":", "").replace("\n", " ").trim()).append(':');
        for (int i = 0; i < vals.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(vals[i]);
        }
        return sb.toString();
    }

    /** Reads a preset code. Returns null if it isn't one. Older 7-number codes work too. */
    static Decoded decode(String code) {
        if (code == null) return null;
        code = code.trim();
        int start = code.indexOf("GLIMMER:");
        if (start < 0) return null;
        String[] parts = code.substring(start + 8).split(":");
        if (parts.length < 2) return null;
        String name = parts[0].trim();
        String[] nums = parts[1].trim().split("\\s*,\\s*");
        if (nums.length < 7 || nums.length > COUNT) return null;
        int[] vals = PRESETS[0].clone();
        try {
            for (int i = 0; i < nums.length; i++) {
                int x = Integer.parseInt(nums[i].replaceAll("[^0-9-]", ""));
                if (x < 0 || x > 100) return null;
                vals[i] = x;
            }
        } catch (NumberFormatException e) {
            return null;
        }
        if (name.isEmpty()) name = "Shared preset";
        if (name.length() > 20) name = name.substring(0, 20);
        return new Decoded(name, vals);
    }

    /** Index of the first entry equal to {@code cur}, or -1. */
    static int indexOf(List<int[]> all, int[] cur) {
        for (int i = 0; i < all.size(); i++) {
            if (java.util.Arrays.equals(all.get(i), cur)) return i;
        }
        return -1;
    }

    /**
     * Next (dir = 1) or previous (dir = -1) entry, wrapping around.
     * {@code current} may be -1 (no match): next goes to the first, previous to the last.
     */
    static int cycle(int size, int current, int dir) {
        if (size <= 0) return -1;
        if (current < 0) return dir > 0 ? 0 : size - 1;
        return Math.floorMod(current + dir, size);
    }

    /** The nine slider values (0..100, may be fractions) as the numbers the shader uses. */
    static float[] toShader(float[] p) {
        float[] v = new float[COUNT];
        v[0] = p[0] / 100f;                 // sharpen 0..1
        v[1] = 0.6f + p[1] / 100f * 0.8f;   // contrast 0.6..1.4
        v[2] = p[2] / 100f * 2f;            // saturation 0..2
        v[3] = (p[3] - 50) / 50f;           // warmth -1..1
        v[4] = p[4] / 100f;                 // glow 0..1
        v[5] = p[5] / 100f;                 // vignette 0..1
        v[6] = 0.7f + p[6] / 100f * 0.6f;   // brightness 0.7..1.3
        v[7] = (p[7] - 50) / 50f;           // shadows -1..1
        v[8] = (p[8] - 50) / 50f;           // highlights -1..1
        return v;
    }

    /** A slider value moved by {@code delta}, kept between 0 and 100. */
    static int step(int v, int delta) {
        return Math.max(0, Math.min(100, v + delta));
    }

    private Presets() {}
}
