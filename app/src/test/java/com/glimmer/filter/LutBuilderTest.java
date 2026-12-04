package com.glimmer.filter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LutBuilderTest {

    private static int at(byte[] lut, int r, int g, int b, int ch) {
        return lut[(g * LutBuilder.WIDTH + b * LutBuilder.SIZE + r) * 4 + ch] & 255;
    }

    private static double meanDiff(byte[] a, byte[] b) {
        double d = 0;
        for (int i = 0; i < a.length; i++) d += Math.abs((a[i] & 255) - (b[i] & 255));
        return d / a.length;
    }

    @Test public void sizeIsRight() {
        assertEquals(256 * 16 * 4, LutBuilder.build(0).length);
        assertEquals(LutBuilder.COUNT, LutBuilder.NAMES.length);
        assertEquals(LutBuilder.COUNT, LutBuilder.INFO.length);
    }

    @Test public void lookZeroIsTheExactIdentity() {
        byte[] lut = LutBuilder.build(0);
        for (int g = 0; g < 16; g++) for (int b = 0; b < 16; b++) for (int r = 0; r < 16; r++) {
            assertEquals(r * 17, at(lut, r, g, b, 0));
            assertEquals(g * 17, at(lut, r, g, b, 1));
            assertEquals(b * 17, at(lut, r, g, b, 2));
            assertEquals(255, at(lut, r, g, b, 3));
        }
    }

    @Test public void unknownLooksAreTheIdentityToo() {
        assertEquals(0.0, meanDiff(LutBuilder.build(0), LutBuilder.build(99)), 0.0);
    }

    @Test public void everyLookDiffersFromIdentityAndFromEachOther() {
        for (int a = 0; a < LutBuilder.COUNT; a++) {
            for (int b = a + 1; b < LutBuilder.COUNT; b++) {
                double d = meanDiff(LutBuilder.build(a), LutBuilder.build(b));
                assertTrue("look " + a + " vs " + b + " only differ by " + d, d > 2.0);
            }
        }
    }

    @Test public void looksAreAlwaysOpaque() {
        for (int look = 0; look < LutBuilder.COUNT; look++) {
            byte[] lut = LutBuilder.build(look);
            for (int i = 3; i < lut.length; i += 4) assertEquals(255, lut[i] & 255);
        }
    }

    @Test public void tealAndOrangeIsTealInShadowsAndWarmInLights() {
        float[] dark = {0.15f, 0.15f, 0.15f};
        LutBuilder.apply(1, dark);
        assertTrue(dark[2] > dark[0]);
        float[] light = {0.85f, 0.85f, 0.85f};
        LutBuilder.apply(1, light);
        assertTrue(light[0] > light[2]);
    }

    @Test public void fadedFilmLiftsBlacks() {
        float[] black = {0f, 0f, 0f};
        LutBuilder.apply(2, black);
        assertTrue(black[0] > 0.05f && black[1] > 0.05f);
    }

    @Test public void warmIsWarmAndCoolIsCool() {
        float[] w = {0.5f, 0.5f, 0.5f}, c = {0.5f, 0.5f, 0.5f};
        LutBuilder.apply(3, w);
        LutBuilder.apply(4, c);
        assertTrue(w[0] > w[2]);
        assertTrue(c[2] > c[0]);
    }

    @Test public void valuesNeverLeaveTheRange() {
        for (int look = 0; look < LutBuilder.COUNT; look++) {
            float[] c = {1f, 1f, 1f};
            LutBuilder.apply(look, c);
            for (float v : c) assertTrue(v >= 0f && v <= 1f);
            float[] d = {0f, 0f, 0f};
            LutBuilder.apply(look, d);
            for (float v : d) assertTrue(v >= 0f && v <= 1f);
        }
    }
}
