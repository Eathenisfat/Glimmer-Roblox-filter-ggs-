package com.glimmer.filter;

/**
 * Turns the Smart picture settings into the numbers the shader uses. Everything off = all zero
 * (the shader then skips every one of these steps). No Android code.
 */
final class SmartFx {
    /** Indexes into the values array. */
    static final int LOCAL = 0, FXAA = 1, VIS = 2, LUT = 3, CB = 4, COUNT = 5;
    /** The shader's uniform names, same order. */
    static final String[] UNIFORMS = {"uLocal", "uFxaa", "uVis", "uLutAmt", "uCbOn"};

    /**
     * @param out COUNT values (0 = off)
     * @param cbMat 9 values, column-major, filled with the color-blind matrix (identity when off)
     * @param heavyOn false = the guard says heavy effects must be off right now
     */
    static void compute(boolean localOn, int localAmt, boolean edge, boolean lutOn, int lutLook, int lutAmt,
                        boolean cbOn, int cbMode, int cbAmt, boolean visOn, int visAmt, boolean heavyOn,
                        float[] out, float[] cbMat) {
        out[LOCAL] = localOn && heavyOn ? pct(localAmt) : 0f;
        out[FXAA] = edge && heavyOn ? 1f : 0f;
        out[VIS] = visOn && heavyOn ? pct(visAmt) : 0f;
        out[LUT] = lutOn && lutLook > 0 && lutLook < LutBuilder.COUNT ? pct(lutAmt) : 0f;
        boolean cb = cbOn && cbMode >= 1 && cbMode <= 3 && cbAmt > 0;
        out[CB] = cb ? 1f : 0f;
        ColorBlind.fillGl(cb ? cbMode : 0, pct(cbAmt), cbMat);
    }

    private static float pct(int v) {
        return Math.max(0, Math.min(100, v)) / 100f;
    }

    private SmartFx() {}
}
