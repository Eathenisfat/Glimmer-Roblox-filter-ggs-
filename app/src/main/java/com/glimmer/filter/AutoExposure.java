package com.glimmer.filter;

/**
 * Auto brightness. Looks at how bright the scene is and slowly eases brightness / shadows /
 * contrast (as offsets added to the user's slider values) toward a target.
 * Smoothing + a dead band + a maximum change rate keep it from flickering or "pumping".
 * The probe measures the picture BEFORE our own changes, so there is no feedback loop.
 * No Android code.
 */
final class AutoExposure {
    static final float TARGET = 0.42f;
    /** Brightness has to move this far from the value we last reacted to before we react again. */
    static final float DEAD_BAND = 0.04f;
    /** Below both of these a frame counts as a black screen. */
    static final float BLACK_BRIGHTNESS = 0.03f, BLACK_CONTRAST = 0.03f;
    /** Time constant of the brightness smoothing, seconds. */
    static final float SMOOTH_SECS = 1.5f;
    /** Largest offsets (shader units). */
    static final float MAX_BRIGHT = 0.22f, MAX_SHADOW = 0.5f, MAX_CONTRAST = 0.08f;
    /** Fastest the offsets may move, per second. A full swing takes more than a second. */
    static final float RATE_BRIGHT = 0.10f, RATE_SHADOW = 0.25f, RATE_CONTRAST = 0.04f;

    /** Offsets to add to the shader values brightness (x), shadows and contrast (x). */
    float dBright, dShadow, dContrast;

    private boolean primed;
    private float smooth;   // smoothed scene brightness
    private float held;     // brightness we last reacted to (dead band)

    void reset() {
        dBright = 0f; dShadow = 0f; dContrast = 0f;
        primed = false;
    }

    /** True while all offsets are zero. */
    boolean isIdle() {
        return dBright == 0f && dShadow == 0f && dContrast == 0f;
    }

    /**
     * @param brightness scene brightness 0..1 (NaN is ignored)
     * @param dt seconds since the last call
     * @param strength 0..1 (0 = no change at all)
     */
    void update(float brightness, float dt, float strength) {
        update(brightness, 1f, dt, strength);
    }

    /**
     * Same, with the scene's contrast (0..1). A near-black, almost flat frame (loading or black screen)
     * is ignored: we keep what we have instead of ramping up to "lift" a screen with nothing on it.
     */
    void update(float brightness, float contrast, float dt, float strength) {
        if (Float.isNaN(brightness) || Float.isNaN(contrast) || Float.isNaN(dt) || dt <= 0f) return;
        if (brightness < BLACK_BRIGHTNESS && contrast < BLACK_CONTRAST) return;
        dt = Math.min(dt, 0.5f);
        strength = Float.isNaN(strength) ? 0f : Math.max(0f, Math.min(1f, strength));
        float b = Math.max(0f, Math.min(1f, brightness));
        if (!primed) { smooth = b; held = b; primed = true; }
        smooth += (b - smooth) * (1f - (float) Math.exp(-dt / SMOOTH_SECS));
        if (Math.abs(smooth - held) > DEAD_BAND) held = smooth;

        float err = TARGET - held;                       // + = scene too dark
        float wantB = clamp(err * 0.9f, -MAX_BRIGHT, MAX_BRIGHT) * strength;
        float wantS = clamp(err * 1.8f, -MAX_SHADOW * 0.4f, MAX_SHADOW) * strength;
        float wantC = clamp(-err * 0.25f, -MAX_CONTRAST, MAX_CONTRAST) * strength;
        dBright = step(dBright, wantB, RATE_BRIGHT * dt);
        dShadow = step(dShadow, wantS, RATE_SHADOW * dt);
        dContrast = step(dContrast, wantC, RATE_CONTRAST * dt);
    }

    private static float step(float cur, float want, float maxStep) {
        float d = want - cur;
        if (Math.abs(d) <= maxStep) return want;
        return cur + Math.signum(d) * maxStep;
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
