package com.glimmer.filter;

import org.json.JSONObject;

/**
 * Extra picture effects beyond the nine sliders. They are all post-processing on the finished
 * picture shown on your screen: Glimmer never modifies, hooks or injects into Roblox.
 * Each one is stored as 0..100 like the sliders. No Android code, so it can be unit tested.
 */
final class Effects {
    static final String[] NAMES = {
            "Ground gloss", "Horizon height", "Shadow tint", "Highlight tint", "Gamma",
            "Glow size", "Haze", "Film grain", "Color fringe"};
    /** Names used in the Claude tools (JSON keys). */
    static final String[] KEYS = {
            "ground_gloss", "horizon", "shadow_tint", "highlight_tint", "gamma",
            "glow_size", "haze", "film_grain", "color_fringe"};
    static final String[] HELP = {
            "Fake shiny reflection on the ground: mirrors the brighter parts above the horizon line into the area below it.",
            "Where the ground ends and the horizon is, as % of the screen height from the bottom (used by Ground gloss and Haze).",
            "Tint of dark areas: 0 cool/blue, 50 none, 100 warm/orange.",
            "Tint of bright areas: 0 cool/blue, 50 none, 100 warm/orange.",
            "Midtone brightness curve: 50 unchanged, lower = darker midtones, higher = lighter.",
            "How far the glow spreads: 50 unchanged, higher = wider glow.",
            "Misty/foggy look that is stronger toward the top of the screen.",
            "Film grain noise (good for horror or a gritty look).",
            "Red and blue split a little toward the screen edges, like a cheap lens."};
    static final int COUNT = NAMES.length;
    /** The shader's uniform names, in the same order. */
    static final String[] UNIFORMS = {
            "uGloss", "uHorizon", "uTintS", "uTintH", "uGammaD", "uGlowD", "uHaze", "uGrain", "uChroma"};

    /** Everything off or unchanged. */
    static final int[] DEFAULT = {0, 45, 50, 50, 50, 50, 0, 0, 0};
    private static final int[] LO = {0, 20, 10, 10, 25, 20, 0, 0, 0};
    private static final int[] HI = {90, 80, 90, 90, 75, 90, 60, 50, 60};

    /** 0..100 values to the numbers the shader uses. All zero (apart from the horizon) means "no change". */
    static float[] map(int[] p) {
        float[] v = new float[COUNT];
        v[0] = p[0] / 100f;               // ground gloss 0..1
        v[1] = p[1] / 100f;               // horizon 0..1 of the height from the bottom
        v[2] = (p[2] - 50) / 50f;         // shadow tint -1..1
        v[3] = (p[3] - 50) / 50f;         // highlight tint -1..1
        v[4] = (p[4] - 50) / 50f * 0.3f;  // gamma change -0.3..0.3
        v[5] = (p[5] - 50) / 50f * 0.5f;  // glow size change -0.5..0.5
        v[6] = p[6] / 100f;               // haze 0..1
        v[7] = p[7] / 100f;               // grain 0..1
        v[8] = p[8] / 100f;               // color fringe 0..1
        return v;
    }

    /** Keeps each effect in a range that stays playable. */
    static int[] clamp(int[] v) {
        int[] out = new int[COUNT];
        for (int i = 0; i < COUNT; i++) out[i] = Math.max(LO[i], Math.min(HI[i], i < v.length ? v[i] : DEFAULT[i]));
        return out;
    }

    /** True if every effect is at its "off" value. */
    static boolean isDefault(int[] v) {
        for (int i = 0; i < COUNT; i++) if (v[i] != DEFAULT[i]) return false;
        return true;
    }

    /**
     * Applies the numbers found in {@code args} (by JSON key) on top of {@code current}.
     * Keys that aren't there are left alone; unknown keys and non-numbers are ignored.
     */
    static int[] applyJson(int[] current, JSONObject args) {
        int[] out = current.clone();
        if (args != null) {
            for (int i = 0; i < COUNT; i++) {
                if (args.has(KEYS[i]) && args.opt(KEYS[i]) instanceof Number) {
                    out[i] = (int) Math.round(args.optDouble(KEYS[i]));
                }
            }
        }
        return clamp(out);
    }

    /** Same for the nine sliders (keys: sharpen, contrast, ...), kept in the AI look's safe ranges. */
    static int[] applySliderJson(int[] current, JSONObject args) {
        int[] out = current.clone();
        if (args != null) {
            for (int i = 0; i < Presets.COUNT; i++) {
                String key = Presets.NAMES[i].toLowerCase(java.util.Locale.US);
                if (args.has(key) && args.opt(key) instanceof Number) out[i] = (int) Math.round(args.optDouble(key));
            }
        }
        return AiLook.clamp(out);
    }

    private Effects() {}
}
