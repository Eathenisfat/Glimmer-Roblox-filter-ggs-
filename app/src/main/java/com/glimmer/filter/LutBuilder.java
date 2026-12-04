package com.glimmer.filter;

/**
 * Builds the small color-look image (a 16 x 16 x 16 cube unrolled into a 256 x 16 picture) for each
 * built-in film look, from simple color math. Look 0 = Off = the exact identity. No Android code.
 *
 * Layout: pixel x = blue * 16 + red, pixel y = green (each 0..15).
 */
final class LutBuilder {
    static final int SIZE = 16, WIDTH = SIZE * SIZE, HEIGHT = SIZE;
    static final String[] NAMES = {"Off", "Teal and orange", "Faded film", "Warm vintage", "Cool night"};
    static final String[] INFO = {"", "blue shadows, warm skin and lights", "soft, washed, old-photo feel",
            "golden, cozy", "blue, calm, moody"};
    static final int COUNT = NAMES.length;

    /** RGBA bytes, WIDTH x HEIGHT, row 0 first (green = 0). Unknown looks give the identity. */
    static byte[] build(int look) {
        byte[] out = new byte[WIDTH * HEIGHT * 4];
        float[] c = new float[3];
        for (int g = 0; g < SIZE; g++) {
            for (int b = 0; b < SIZE; b++) {
                for (int r = 0; r < SIZE; r++) {
                    c[0] = r / 15f; c[1] = g / 15f; c[2] = b / 15f;
                    apply(look, c);
                    int o = (g * WIDTH + b * SIZE + r) * 4;
                    out[o] = toByte(c[0]);
                    out[o + 1] = toByte(c[1]);
                    out[o + 2] = toByte(c[2]);
                    out[o + 3] = (byte) 255;
                }
            }
        }
        return out;
    }

    /** One color through a look (in place, values 0..1). */
    static void apply(int look, float[] c) {
        float l = 0.2126f * c[0] + 0.7152f * c[1] + 0.0722f * c[2];
        switch (look) {
            case 1: { // Teal and orange: blue-green shadows, orange lights, a bit more contrast
                float sh = (1f - l) * (1f - l), hi = l * l;
                c[0] += -0.09f * sh + 0.07f * hi;
                c[1] += 0.03f * sh;
                c[2] += 0.10f * sh - 0.05f * hi;
                contrast(c, 1.08f);
                break;
            }
            case 2: { // Faded film: lifted blacks, soft whites, less color, slight green-warm cast
                sat(c, l, 0.78f);
                for (int i = 0; i < 3; i++) c[i] = 0.09f + c[i] * 0.84f;
                c[0] += 0.015f; c[1] += 0.01f; c[2] -= 0.01f;
                break;
            }
            case 3: { // Warm vintage: golden cast, a little sepia, soft contrast
                sat(c, l, 0.88f);
                c[0] = c[0] * 1.06f + 0.03f;
                c[1] = c[1] * 1.0f + 0.01f;
                c[2] = c[2] * 0.88f;
                contrast(c, 0.94f);
                break;
            }
            case 4: { // Cool night: blue cast, a little darker, calm colors
                sat(c, l, 0.8f);
                c[0] = c[0] * 0.8f;
                c[1] = c[1] * 0.92f + 0.01f;
                c[2] = c[2] * 1.08f + 0.03f;
                for (int i = 0; i < 3; i++) c[i] *= 0.88f;
                break;
            }
            default:
                break; // 0 = identity
        }
        for (int i = 0; i < 3; i++) c[i] = Math.max(0f, Math.min(1f, c[i]));
    }

    private static void sat(float[] c, float l, float s) {
        for (int i = 0; i < 3; i++) c[i] = l + (c[i] - l) * s;
    }

    private static void contrast(float[] c, float k) {
        for (int i = 0; i < 3; i++) c[i] = (c[i] - 0.5f) * k + 0.5f;
    }

    private static byte toByte(float v) {
        return (byte) Math.round(Math.max(0f, Math.min(1f, v)) * 255f);
    }

    private LutBuilder() {}
}
