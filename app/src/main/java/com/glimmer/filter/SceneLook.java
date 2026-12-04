package com.glimmer.filter;

/**
 * Auto look: blends the built-in presets from what is on screen (dark, flat, dull, very bright and
 * colorful). Plain rules, no AI. The blend changes slowly so the look never jumps.
 * Output is a set of slider values (0..100) to mix with the user's own. No Android code.
 */
final class SceneLook {
    /** Preset weights, index = Presets.PRESETS row (0 = Off). They always add up to 1. */
    final float[] weights = new float[Presets.PRESETS.length];
    /** Smoothed stats we react to. */
    private float sB = 0.45f, sS = 0.4f, sC = 0.2f;
    private boolean primed;

    SceneLook() { reset(); }

    void reset() {
        java.util.Arrays.fill(weights, 0f);
        weights[0] = 1f;
        primed = false;
    }

    /** Wanted weights for one scene (before smoothing). Sum is 1; weight 0 is "no change". */
    static float[] rules(float brightness, float saturation, float contrast) {
        float dark = ramp(brightness, 0.35f, 0.15f);       // dark scene
        float bright = ramp(brightness, 0.6f, 0.8f);       // very bright scene
        float flat = ramp(contrast, 0.20f, 0.08f);         // flat, low contrast
        float dull = ramp(saturation, 0.35f, 0.15f);       // washed-out colors
        float colorful = ramp(saturation, 0.4f, 0.6f);

        float[] w = new float[Presets.PRESETS.length];
        w[1] = dull * 0.8f;                  // Vivid: bring colors back
        w[2] = flat * 0.8f;                  // Crisp: add punch and edges
        w[4] = dark * 0.7f;                  // Warm: cozy and slightly brighter in the dark
        w[3] = bright * colorful * 0.7f;     // Cinematic: calm a very bright, colorful scene
        float sum = w[1] + w[2] + w[3] + w[4];
        if (sum > 1f) { for (int i = 1; i < w.length; i++) w[i] /= sum; sum = 1f; }
        w[0] = 1f - sum;
        return w;
    }

    /** 0 at {@code a}, 1 at {@code b}, linear in between (a may be bigger than b). */
    static float ramp(float v, float a, float b) {
        return Math.max(0f, Math.min(1f, (v - a) / (b - a)));
    }

    /** Call with fresh stats (about 10 times a second). */
    void update(SceneStats s, float dt) {
        if (s == null || Float.isNaN(dt) || dt <= 0f) return;
        dt = Math.min(dt, 0.5f);
        if (!primed) { sB = s.brightness; sS = s.saturation; sC = s.contrast; primed = true; }
        float a = 1f - (float) Math.exp(-dt / 3f);        // slow: about 3 s
        sB += (s.brightness - sB) * a;
        sS += (s.saturation - sS) * a;
        sC += (s.contrast - sC) * a;
        float[] want = rules(sB, sS, sC);
        float maxStep = 0.06f * dt;                        // a full change takes ~16 s
        float sum = 0f;
        for (int i = 1; i < weights.length; i++) {
            float d = want[i] - weights[i];
            weights[i] += Math.abs(d) <= maxStep ? d : Math.signum(d) * maxStep;
            sum += weights[i];
        }
        weights[0] = Math.max(0f, 1f - sum);
    }

    /** The blended slider values (0..100). */
    float[] sliders() {
        float[] out = new float[Presets.COUNT];
        for (int p = 0; p < weights.length; p++) {
            for (int i = 0; i < Presets.COUNT; i++) out[i] += weights[p] * Presets.PRESETS[p][i];
        }
        return out;
    }

    private static final float[][] PRESET_SHADER = new float[Presets.PRESETS.length][];
    static {
        for (int p = 0; p < PRESET_SHADER.length; p++) {
            float[] f = new float[Presets.COUNT];
            for (int i = 0; i < f.length; i++) f[i] = Presets.PRESETS[p][i];
            PRESET_SHADER[p] = Presets.toShader(f);
        }
    }

    /**
     * Moves the user's shader values toward the auto look:
     * eff += strength * sum(weight * (preset - eff)) over the presets other than Off.
     * Weight left over on "Off" means "keep the user's values". Glow is never touched (it is the costly one).
     */
    void apply(float[] eff, float strength) {
        float s = Math.max(0f, Math.min(1f, strength));
        for (int i = 0; i < eff.length && i < Presets.COUNT; i++) {
            if (i == 4) continue;
            float d = 0f;
            for (int p = 1; p < weights.length; p++) d += weights[p] * (PRESET_SHADER[p][i] - eff[i]);
            eff[i] += s * d;
        }
    }
}
