package com.glimmer.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ColorBlindTest {

    @Test public void strengthZeroOrOffIsTheIdentity() {
        for (int mode = 0; mode <= 3; mode++) {
            float[] m = ColorBlind.rowMatrix(mode, 0f);
            for (int i = 0; i < 9; i++) assertEquals(i % 4 == 0 ? 1f : 0f, m[i], 1e-6f);
        }
        float[] off = ColorBlind.rowMatrix(0, 1f);
        for (int i = 0; i < 9; i++) assertEquals(i % 4 == 0 ? 1f : 0f, off[i], 0f);
    }

    @Test public void aGreyStaysGreyForEveryModeAndStrength() {
        for (int mode = 1; mode <= 3; mode++) {
            for (float s = 0f; s <= 1.001f; s += 0.25f) {
                float[] m = ColorBlind.rowMatrix(mode, s);
                for (float g = 0f; g <= 1.001f; g += 0.1f) {
                    float[] o = ColorBlind.apply(m, g, g, g);
                    assertEquals(g, o[0], 1e-4f);
                    assertEquals(g, o[1], 1e-4f);
                    assertEquals(g, o[2], 1e-4f);
                }
            }
        }
    }

    @Test public void everyRowAddsUpToOne() {
        for (int mode = 1; mode <= 3; mode++) {
            float[] m = ColorBlind.rowMatrix(mode, 1f);
            for (int r = 0; r < 3; r++) assertEquals(1f, m[r * 3] + m[r * 3 + 1] + m[r * 3 + 2], 1e-4f);
        }
    }

    @Test public void redAndGreenChangeForRedGreenTypes() {
        for (int mode = 1; mode <= 2; mode++) {
            float[] m = ColorBlind.rowMatrix(mode, 1f);
            float[] red = ColorBlind.apply(m, 0.9f, 0.2f, 0.2f);
            float[] green = ColorBlind.apply(m, 0.2f, 0.7f, 0.2f);
            assertTrue("red moved", Math.abs(red[1] - 0.2f) > 0.05f || Math.abs(red[2] - 0.2f) > 0.05f);
            assertTrue("green moved", Math.abs(green[0] - 0.2f) > 0.02f || Math.abs(green[1] - 0.7f) > 0.02f
                    || Math.abs(green[2] - 0.2f) > 0.02f);
        }
    }

    @Test public void blueChangesForTritanopia() {
        float[] m = ColorBlind.rowMatrix(3, 1f);
        float[] blue = ColorBlind.apply(m, 0.2f, 0.3f, 0.9f);
        assertTrue(Math.abs(blue[0] - 0.2f) > 0.03f || Math.abs(blue[1] - 0.3f) > 0.03f);
    }

    @Test public void strengthFadesInSmoothly() {
        float[] half = ColorBlind.apply(ColorBlind.rowMatrix(2, 0.5f), 0.9f, 0.2f, 0.2f);
        float[] full = ColorBlind.apply(ColorBlind.rowMatrix(2, 1f), 0.9f, 0.2f, 0.2f);
        assertTrue(Math.abs(full[2] - 0.2f) > Math.abs(half[2] - 0.2f));
    }

    @Test public void matricesAreSane() {
        for (int mode = 1; mode <= 3; mode++) {
            for (float v : ColorBlind.rowMatrix(mode, 1f)) assertTrue(!Float.isNaN(v) && Math.abs(v) < 3f);
        }
        // Bad numbers fall back to the identity instead of poisoning the picture.
        assertEquals(1f, ColorBlind.rowMatrix(2, Float.NaN)[0], 0f);
        assertEquals(0f, ColorBlind.rowMatrix(9, 1f)[1], 0f);
    }

    @Test public void glMatrixIsTheTranspose() {
        float[] r = ColorBlind.rowMatrix(1, 1f), g = ColorBlind.glMatrix(1, 1f);
        for (int row = 0; row < 3; row++) for (int col = 0; col < 3; col++)
            assertEquals(r[row * 3 + col], g[col * 3 + row], 0f);
    }

    @Test public void outputIsClamped() {
        float[] o = ColorBlind.apply(ColorBlind.rowMatrix(1, 1f), 1f, 0f, 0f);
        for (float v : o) assertTrue(v >= 0f && v <= 1f);
    }
}
