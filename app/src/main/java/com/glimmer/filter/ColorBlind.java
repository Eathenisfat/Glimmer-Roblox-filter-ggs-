package com.glimmer.filter;

/**
 * Color-blind help ("daltonization"): works out which colors the viewer cannot tell apart and moves
 * that difference into colors they can see. One 3 x 3 matrix, strength built in; a grey stays grey
 * because every row of the matrix adds up to 1. No Android code.
 */
final class ColorBlind {
    static final String[] NAMES = {"Off", "Protanopia", "Deuteranopia", "Tritanopia"};
    static final String[] INFO = {"", "trouble with red (reds look dark or brownish)",
            "trouble with green (reds and greens look alike)",
            "trouble with blue (blue and green, yellow and pink look alike)"};

    // How a person with each type sees colors (Vienot et al. 1999), rows = output R, G, B.
    private static final float[][] SIM_PROTAN = {{0.56667f, 0.43333f, 0f}, {0.55833f, 0.44167f, 0f}, {0f, 0.24167f, 0.75833f}};
    private static final float[][] SIM_DEUTAN = {{0.625f, 0.375f, 0f}, {0.7f, 0.3f, 0f}, {0f, 0.3f, 0.7f}};
    private static final float[][] SIM_TRITAN = {{0.95f, 0.05f, 0f}, {0f, 0.43333f, 0.56667f}, {0f, 0.475f, 0.525f}};
    // Where the lost difference goes: red/green trouble -> into green and blue; blue trouble -> into red and green.
    private static final float[][] SHIFT_RG = {{0f, 0f, 0f}, {0.7f, 1f, 0f}, {0.7f, 0f, 1f}};
    private static final float[][] SHIFT_B = {{1f, 0f, 0.7f}, {0f, 1f, 0.7f}, {0f, 0f, 0f}};

    /**
     * Row-major 3 x 3: out = A * in. A = I + strength * Shift * (I - Simulate).
     * Mode 0 (or strength 0) = the identity.
     */
    static float[] rowMatrix(int mode, float strength) {
        float[] out = new float[9];
        fill(mode, strength, out, false);
        return out;
    }

    /** The same matrix in the column-major order OpenGL wants for a mat3 uniform. */
    static float[] glMatrix(int mode, float strength) {
        float[] out = new float[9];
        fill(mode, strength, out, true);
        return out;
    }

    /** Writes the matrix into {@code out} (9 floats) without creating garbage. */
    static void fillGl(int mode, float strength, float[] out) {
        fill(mode, strength, out, true);
    }

    private static void fill(int mode, float strength, float[] out, boolean columnMajor) {
        boolean on = mode >= 1 && mode <= 3 && !Float.isNaN(strength);
        float s = on ? Math.max(0f, Math.min(1f, strength)) : 0f;
        float[][] sim = mode == 1 ? SIM_PROTAN : mode == 2 ? SIM_DEUTAN : SIM_TRITAN;
        float[][] shift = mode == 3 ? SHIFT_B : SHIFT_RG;
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                float v = 0f;
                if (on) {
                    for (int k = 0; k < 3; k++) v += shift[r][k] * ((k == c ? 1f : 0f) - sim[k][c]);
                }
                out[columnMajor ? c * 3 + r : r * 3 + c] = (r == c ? 1f : 0f) + s * v;
            }
        }
    }

    /** Applies the matrix to one color (clamped to 0..1). For tests and the shader check. */
    static float[] apply(float[] rowMatrix, float r, float g, float b) {
        float[] o = new float[3];
        for (int i = 0; i < 3; i++) {
            o[i] = Math.max(0f, Math.min(1f, rowMatrix[i * 3] * r + rowMatrix[i * 3 + 1] * g + rowMatrix[i * 3 + 2] * b));
        }
        return o;
    }

    private ColorBlind() {}
}
